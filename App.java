// Smart Number Guessing Game - single-file edition (backend + frontend).
// Requires Java 17 or newer.
// Run with run.bat, or: javac --add-modules jdk.httpserver App.java && java --add-modules jdk.httpserver App

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class App {
    private static final int PORT = 8080;
    private static final int MAX_SESSIONS = 4096;
    private static final long SESSION_IDLE_NANOS = TimeUnit.HOURS.toNanos(2);
    private static final String SESSION_HEADER = "X-Game-Session";
    private static final Map<String, Session> sessions = new LinkedHashMap<>(16, 0.75f, true);

    private static final class Session {
        final GameService game = new GameService();
        long lastUsed;

        Session(long now) { lastUsed = now; }
    }

    private static synchronized Session playerSession(HttpExchange ex, boolean create)
            throws InvalidGuessException {
        long now = System.nanoTime();
        String token = ex.getRequestHeaders().getFirst(SESSION_HEADER);
        Session session = token == null ? null : sessions.get(token);
        if (session != null && now - session.lastUsed < SESSION_IDLE_NANOS) {
            session.lastUsed = now;
            return session;
        }
        if (session != null) sessions.remove(token);
        if (!create) throw new InvalidGuessException("Your game session ended. Reload the page to start fresh.");

        sessions.entrySet().removeIf(entry -> now - entry.getValue().lastUsed >= SESSION_IDLE_NANOS);
        while (sessions.size() >= MAX_SESSIONS) {
            sessions.remove(sessions.keySet().iterator().next());
        }
        do { token = UUID.randomUUID().toString(); } while (sessions.containsKey(token));
        session = new Session(now);
        sessions.put(token, session);
        ex.getResponseHeaders().set(SESSION_HEADER, token);
        return session;
    }

    private static final String INDEX_HTML = """
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>Smart Number Guessing Game</title>
  <link rel="preconnect" href="https://fonts.googleapis.com" />
  <link rel="preconnect" href="https://fonts.gstatic.com" crossorigin />
  <link href="https://fonts.googleapis.com/css2?family=Instrument+Serif:ital@0;1&family=Azeret+Mono:wght@400;500;600&display=swap" rel="stylesheet" />
  <script src="https://cdn.jsdelivr.net/npm/@tailwindcss/browser@4"></script>
  <style type="text/tailwindcss">
    @theme {
      --font-sans: 'Instrument Serif', ui-sans-serif, system-ui, sans-serif;
      --font-mono: 'Azeret Mono', ui-monospace, SFMono-Regular, monospace;
    }
  </style>
  <style>

:root{--bone:#E7E3DA;--secondary:#DCD7CB;--ink:#1A1917;--secondary-ink:#4A4741;--muted:#6E6A61;--pigment:#9B3418;--hair:rgba(26,25,23,.16);--serif:'Instrument Serif',Georgia,serif;--mono:'Azeret Mono',ui-monospace,monospace}
*{box-sizing:border-box}
[hidden]{display:none!important}
html{scroll-behavior:smooth;scroll-padding-top:60px}
body{margin:0;background:var(--bone)!important;color:var(--ink)!important;font-family:var(--mono);color-scheme:light}
button{border-radius:0!important;font-family:var(--mono);cursor:pointer}
button:focus-visible,a:focus-visible{outline:2px solid var(--pigment);outline-offset:4px}
button:disabled{opacity:.5;cursor:not-allowed}
.editorial-site{padding-top:60px;overflow:clip}
.editorial-site h1,.editorial-site h2,.editorial-exit h2{font-family:var(--serif);font-weight:400;letter-spacing:-.015em;line-height:1.02;margin:0;color:var(--ink)}
.editorial-site h1 em,.editorial-site h2 em,.editorial-exit h2 em{font-style:italic;color:var(--pigment)}
.eyebrow,.mono-label{font-family:var(--mono);font-size:10.5px;font-weight:500;letter-spacing:.16em;line-height:1.6;text-transform:uppercase}
.eyebrow{color:var(--pigment);margin:0 0 18px}
.mono-label{color:var(--muted)}
.mono-body{font-family:var(--mono);font-size:12.5px;color:var(--secondary-ink);line-height:1.85;max-width:470px}
.ink-btn,.outline-btn{display:inline-flex;justify-content:center;align-items:center;font:500 11.5px var(--mono);text-transform:uppercase;letter-spacing:.08em;padding:14px 18px;border:1px solid var(--ink);min-height:44px;transition:color .2s,background .2s}
.ink-btn{background:var(--ink);color:var(--bone)}
.outline-btn{background:transparent;color:var(--ink)}
.ink-btn:hover{background:var(--secondary-ink)}.outline-btn:hover{color:var(--pigment);border-color:var(--pigment)}
.site-nav{position:fixed;top:0;left:0;right:0;z-index:10;height:60px;display:flex;align-items:center;justify-content:space-between;padding:0 5vw;background:rgba(231,227,218,.9);backdrop-filter:blur(14px);border-bottom:1px solid var(--hair)}
.site-brand{font-family:var(--serif);font-size:22px;color:var(--ink);text-decoration:none;white-space:nowrap}
.site-brand span,.closing-wordmark span{color:var(--pigment)}
.nav-links,.nav-actions,.editorial-actions{display:flex;align-items:center;gap:16px}
.nav-links a{font-family:var(--mono);font-size:10.5px;letter-spacing:.15em;text-transform:uppercase;text-decoration:none;color:var(--ink);border-bottom:1px solid transparent;padding:6px 0}
.nav-links a:hover{border-color:var(--pigment);color:var(--pigment)}
.nav-actions .ink-btn,.nav-actions .outline-btn{min-height:36px;padding:8px 13px}
.nav-toggle{display:none}
.editorial-hero{height:calc(100svh - 60px);min-height:490px;position:relative;isolation:isolate;background:var(--secondary);overflow:hidden;display:flex;align-items:center;padding:4vh 5vw}
.hero-copy{width:min(42vw,478px);position:relative;z-index:5;align-self:center}
.hero-copy h1{font-size:clamp(36px,4.3vw,62px);max-width:440px}
.hero-copy .mono-body{margin:24px 0;max-width:405px}
.hero-object{position:absolute;inset:5% 3.5% 5% 43%;pointer-events:none;--hero-shift:0px;--subject-shift:0px;--subject-scale:1;--hero-out:0px}
.word-line{position:absolute;right:0;display:block;text-align:right;font-family:var(--serif);font-weight:400;letter-spacing:-.045em;font-size:clamp(74px,17.5vw,258px);line-height:.82;color:var(--ink);white-space:nowrap;will-change:transform}
.word-upper{top:13%;z-index:3;transform:translate(var(--hero-out),calc(-1 * var(--hero-shift)))}
.word-lower{bottom:14%;z-index:1;transform:translate(var(--hero-out),var(--hero-shift))}
.subject-wrap{position:absolute;left:48%;top:49%;z-index:2;transform:translate(-50%,calc(-50% - var(--subject-shift))) scale(var(--subject-scale));will-change:transform;display:flex;align-items:center;justify-content:center}
.number-object{display:block;height:min(50svh,430px);width:auto;max-width:44vw;filter:drop-shadow(0 12px 8px rgba(26,25,23,.13))}
.hero-caption{position:absolute;bottom:22px;left:5vw;z-index:5}
.hero-scroll{position:absolute;bottom:22px;right:5vw;color:var(--muted);text-decoration:none;z-index:5}
.editorial-section{padding:100px 5vw;border-top:1px solid var(--hair)}
.section-drawing{display:grid;grid-template-columns:minmax(0,.82fr) minmax(0,1fr);gap:8vw;align-items:center}
.section-copy h2,.study-heading h2,.close-row h2{font-size:clamp(42px,6vw,86px)}
.section-copy .mono-body{margin:22px 0 28px}
.rule-list{margin:28px 0 0;border-top:1px solid var(--hair)}
.rule-list div{display:grid;grid-template-columns:minmax(80px,.8fr) minmax(0,1.55fr) minmax(47px,.75fr);gap:12px;padding:17px 0;border-bottom:1px solid var(--hair);font-family:var(--mono);font-size:12.5px;line-height:1.6;align-items:center}
.rule-list dt{color:var(--pigment);font-size:10.5px;letter-spacing:.15em;text-transform:uppercase;font-weight:500}
.rule-list dd{margin:0;color:var(--secondary-ink)}.rule-list dd:last-child{text-align:right;color:var(--ink);font-size:11px}
.drawing{margin:0;min-width:0}.drawing svg{width:100%;height:auto}.drawing figcaption{border-top:1px solid var(--hair);padding:12px 0}
.study-section{height:225svh;background:var(--secondary);border-top:1px solid var(--hair)}
.study-stage{position:sticky;top:60px;height:calc(100svh - 60px);display:grid;grid-template-columns:.8fr 1.2fr;grid-template-rows:minmax(0,1fr) auto;align-items:center;padding:40px 5vw 26px;gap:18px 4vw;overflow:hidden}
.study-heading .mono-body{margin-top:18px}.study-controls{display:flex;gap:8px;margin-top:14px}.study-controls button{padding:7px 12px;min-height:34px;font-size:10px}.study-figure{min-width:0;align-self:center}.study-figure svg{width:100%;height:auto;max-height:50svh}
.study-readout{grid-column:1/-1;display:grid;grid-template-columns:repeat(4,minmax(0,1fr));border-top:1px solid var(--hair);border-bottom:1px solid var(--hair)}
.study-readout>div{padding:15px 18px 15px 0;min-width:0;border-right:1px solid var(--hair)}
.study-readout>div+div{padding-left:18px}.study-readout>div:last-child{border-right:0}
.study-readout strong{display:block;font:500 clamp(17px,3vw,45px)/1.15 var(--mono);margin-top:8px;color:var(--ink);letter-spacing:-.06em;overflow-wrap:anywhere}
.study-readout>div:last-child strong{color:var(--pigment)}
.modes-section .section-copy{max-width:780px;margin-bottom:30px}
.mode-table{border-top:1px solid var(--hair)}
.mode-row{display:grid;grid-template-columns:1.5fr 1fr 1fr .7fr;gap:18px;align-items:center;padding:18px 2px;border-bottom:1px solid var(--hair);font-family:var(--mono);font-size:12.5px;color:var(--secondary-ink)}
.table-head{font-size:10.5px;letter-spacing:.16em;text-transform:uppercase;color:var(--muted)}
.mode-row .mode-name{font-family:var(--serif);font-size:clamp(24px,3.5vw,48px);color:var(--ink);line-height:1.05}
.close-section{padding-bottom:0;overflow:hidden}
.close-row{display:flex;align-items:flex-end;justify-content:space-between;gap:30px;padding-bottom:75px}
.close-row .mono-body{margin-top:18px}
.footer-rule{display:flex;justify-content:space-between;border-top:1px solid var(--hair);padding:16px 0}
.closing-wordmark{font-family:var(--serif);font-size:clamp(80px,20vw,300px);line-height:.82;text-align:center;letter-spacing:-.045em;transform:translateY(.17em);white-space:nowrap}
.editorial-exit{min-height:100svh;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:20px;text-align:center;padding:30px;background:var(--secondary)}
.editorial-exit h2{font-size:clamp(40px,7vw,90px)}
.reveal-ready .reveal-block{opacity:0;transform:translateY(20px);transition:opacity .55s ease,transform .55s ease}
.reveal-ready .reveal-block.revealed{opacity:1;transform:translateY(0)}
.reveal-ready .reveal-block:nth-child(2){transition-delay:.07s}
.reveal-ready .hero-copy,.reveal-ready .hero-object{animation:hero-arrive .65s ease both}
@keyframes hero-arrive{from{opacity:0;translate:0 20px}to{opacity:1;translate:0 0}}
/* Play view uses the same typography, ground and ruled data. */
#gameScreen{max-width:1200px;font-family:var(--mono);background:var(--bone);color:var(--ink)}
#gameScreen h1,#gameScreen h2{font-family:var(--serif);font-weight:400;letter-spacing:-.015em;color:var(--ink)}
#gameScreen h1{font-size:clamp(25px,4vw,42px)}
#gameScreen h2{font-size:29px}
#gameScreen header{border-bottom:1px solid var(--hair);padding-bottom:16px}
#gameScreen #conn{font-size:10px;color:var(--muted)!important;font-family:var(--mono)}
#gameScreen #connDot,#gameScreen #connPing{background:var(--pigment)!important;border-radius:0!important}
#gameScreen #connDot.bg-rose-500,#gameScreen #connPing.bg-rose-400{background:var(--muted)!important}
#gameScreen #modes{background:transparent!important;border:1px solid var(--hair)!important;border-radius:0!important;box-shadow:none!important}
#gameScreen .mode-btn{font-size:11px;font-weight:500;color:var(--secondary-ink)!important;border-bottom:2px solid transparent;background:transparent!important}
#gameScreen .mode-btn[aria-selected="true"]{border-bottom-color:var(--pigment);color:var(--pigment)!important}
#gameScreen .mode-btn span{font-family:var(--mono)!important}
#gameScreen .home-link,#gameScreen #guessBtn,#gameScreen #againBtn{font:500 12px var(--mono);letter-spacing:.05em;padding:12px 16px;border:1px solid var(--ink)!important;background:var(--ink)!important;color:var(--bone)!important}
#gameScreen .home-link{background:transparent!important;color:var(--ink)!important}
#gameScreen [aria-label="Session statistics"]{gap:0;border-top:1px solid var(--hair);border-bottom:1px solid var(--hair)}
#gameScreen [aria-label="Session statistics"]>div{background:transparent!important;box-shadow:none!important;border:0!important;border-right:1px solid var(--hair)!important;border-radius:0!important}
#gameScreen [aria-label="Session statistics"]>div:last-child{border-right:0!important}
#gameScreen [aria-label="Session statistics"]>div>div:first-child{font:500 10.5px var(--mono);letter-spacing:.13em;text-transform:uppercase;color:var(--muted)!important}
#gameScreen [aria-label="Session statistics"]>div>div:nth-child(2){font:400 clamp(24px,3.6vw,44px) var(--mono);letter-spacing:-.06em;color:var(--ink)}
#gameScreen #mPlayed{color:var(--muted)!important}
#gameScreen #attemptBar span{background:var(--hair)!important;border-radius:0!important}
#gameScreen #attemptBar span.bg-zinc-900{background:var(--ink)!important}
#gameScreen main>section{background:transparent!important;border:0!important;border-top:1px solid var(--hair)!important;box-shadow:none!important;border-radius:0!important;padding:24px 8px!important}
#gameScreen #rangeBadge{background:transparent!important;border:0!important;border-radius:0!important;color:var(--muted)!important;font-size:12px}
#gameScreen #rangeBadge span{color:var(--ink)!important}
#gameScreen #guessInput{background:var(--secondary)!important;border:1px solid var(--hair)!important;color:var(--ink)!important;border-radius:0!important;font-family:var(--mono)!important}
#gameScreen #guessInput:focus{outline:1px solid var(--pigment)!important;box-shadow:none!important}
#gameScreen #hintBanner,#gameScreen #resultBanner,#gameScreen #errorBox{border:0!important;border-top:1px solid var(--hair)!important;border-bottom:1px solid var(--hair)!important;border-radius:0!important;background:transparent!important;color:var(--secondary-ink)!important}
#gameScreen #hintBanner>div:first-child{font-size:10.5px;letter-spacing:.15em;text-transform:uppercase;color:var(--muted)!important}
#gameScreen #hintText,#gameScreen #resultTitle,#gameScreen #resultBody{color:var(--ink)!important}
#gameScreen #hintBanner[data-state="correct"] #hintText,#gameScreen #hintBanner[data-state="close"] #hintText,#gameScreen #resultBanner[data-state="correct"] #resultTitle,#gameScreen #errorBox{color:var(--pigment)!important}
#gameScreen #logEmpty,#gameScreen #logCount{color:var(--muted)!important;font:400 11px var(--mono);background:transparent;border:0;border-radius:0;padding-left:0}
#gameScreen #log li{border:0!important;border-bottom:1px solid var(--hair)!important;border-radius:0!important;font-family:var(--mono);background:transparent!important;color:var(--ink)!important;padding-left:0;font-size:12px}
#gameScreen #log li span{background:transparent!important;border:0!important;border-radius:0!important;color:var(--secondary-ink)!important;font-family:var(--mono)!important}
#gameScreen #log li span:last-child[data-state="correct"],#gameScreen #log li span:last-child[data-state="close"]{color:var(--pigment)!important}
@keyframes shake{0%,100%{transform:translateX(0)}25%{transform:translateX(-4px)}75%{transform:translateX(4px)}}
.shake{animation:shake .25s ease-in-out}
@media(max-width:900px){.hero-object{inset:10% 4% 8% 44%}.word-line{font-size:clamp(64px,14vw,158px)}.section-drawing{gap:5vw}.nav-links{gap:10px}.nav-links a{letter-spacing:.07em}.rule-list div{gap:7px;grid-template-columns:minmax(65px,.8fr) minmax(0,1.4fr) minmax(38px,.7fr)}}
@media(max-width:650px){
.site-nav{padding:0 5vw}.site-brand{font-size:20px}.nav-toggle{display:inline-flex}.nav-actions{gap:6px}
.nav-links{display:none;position:fixed;inset:60px 0 0;background:var(--bone);height:calc(100svh - 60px);padding:44px 6vw;flex-direction:column;align-items:flex-start;gap:26px;border-top:1px solid var(--hair)}
.nav-links.open{display:flex}.nav-links a{font-size:14px}
.editorial-hero{height:auto;min-height:calc(100svh - 60px);flex-direction:column;align-items:stretch;justify-content:flex-start;padding:36px 5vw 54px}
.hero-copy{width:100%;align-self:flex-start}.hero-copy h1{font-size:clamp(36px,9vw,52px)}.hero-copy .mono-body{margin:13px 0 17px}
.hero-object{position:relative;inset:auto;min-height:300px;height:min(50svh,360px);margin:20px 0 0;width:100%}
.word-line{font-size:clamp(76px,19vw,130px);right:4%;}.word-upper{top:3%}.word-lower{bottom:6%}.subject-wrap{left:45%;top:47%}.number-object{height:min(35svh,235px);max-width:75vw}
.hero-caption,.hero-scroll{font-size:8.5px;bottom:13px;letter-spacing:.08em}.hero-scroll{right:5vw}
.editorial-section{padding:58px 5vw}.section-drawing{grid-template-columns:1fr;gap:24px}
.section-copy .mono-body{margin:15px 0}.rule-list{margin-top:14px}.rule-list div{font-size:11px;grid-template-columns:minmax(70px,.7fr) minmax(0,1.5fr) minmax(44px,.75fr)}
.rule-list dt,.rule-list dd:last-child{font-size:10px;letter-spacing:.05em}
.study-section{height:210svh}.study-stage{display:flex;flex-direction:column;height:calc(100svh - 60px);padding:20px 5vw;gap:7px;align-items:stretch;justify-content:space-between}
.study-heading h2{font-size:clamp(35px,8vw,55px)}.study-heading .eyebrow{margin-bottom:8px}.study-heading .mono-body{font-size:11px;margin-top:9px;line-height:1.55}
.study-figure{align-self:stretch;flex:1;min-height:0;display:flex;align-items:center}.study-figure svg{max-height:38svh}
.study-readout{grid-template-columns:1fr 1fr}.study-readout>div{padding:9px 5px 9px 0;border-bottom:1px solid var(--hair)}.study-readout>div+div{padding-left:8px}.study-readout>div:nth-child(2){border-right:0}.study-readout strong{font-size:18px}
.mode-row{grid-template-columns:1fr 1fr;gap:8px;padding:13px 0}.table-head{display:none}.mode-row span:nth-child(2)::before{content:"Range ";color:var(--muted);font-size:10px}.mode-row span:nth-child(3)::before{content:"Attempts ";color:var(--muted);font-size:10px}.mode-row span:nth-child(4)::before{content:"Score ";color:var(--muted);font-size:10px}
.close-row{display:block;padding-bottom:38px}.close-row .editorial-actions{margin-top:20px}.close-section{padding-bottom:0}.footer-rule{font-size:8px;letter-spacing:.05em}
#gameScreen header{align-items:stretch}#gameScreen #modes{align-self:stretch;display:flex}#gameScreen .mode-btn{flex:1;padding:7px 3px}#gameScreen [aria-label="Session statistics"]>div:nth-child(2){border-right:0!important}
}
@media(max-height:600px) and (min-width:651px){.editorial-hero{min-height:450px}.hero-object .word-line{font-size:clamp(70px,15vh,130px)}.number-object{height:min(48svh,270px)}.study-stage{padding:18px 5vw 14px}.study-heading h2{font-size:42px}.study-heading .mono-body{font-size:11px}.study-readout strong{font-size:21px}}
@media(prefers-reduced-motion:reduce){html{scroll-behavior:auto}.hero-object,.word-line,.subject-wrap{transform:none;will-change:auto}.subject-wrap{transform:translate(-50%,-50%)}.shake{animation:none}.study-section{height:auto}.study-stage{position:static;height:auto;min-height:430px}.reveal-block{opacity:1!important;transform:none!important}}

  </style>
</head>
<body class="bg-zinc-50 text-zinc-900 font-sans antialiased min-h-screen">
<div id="mainMenu" class="editorial-site" aria-label="Main menu">
  <nav class="site-nav"><a href="#top" class="site-brand">Number Guessing<span>.</span></a><div class="nav-links" id="navLinks"><a href="#how">How to play</a><a href="#study">The study</a><a href="#modesSection">Game modes</a></div><div class="nav-actions"><button id="navToggle" class="outline-btn nav-toggle" type="button" aria-expanded="false" aria-controls="navLinks">Menu</button><button id="navPlay" class="ink-btn" type="button">Play ↗</button></div></nav>
  <section id="top" class="editorial-hero">
    <div class="hero-copy"><p class="eyebrow">01 / A game of deduction</p><h1>Find the <em>hidden number.</em></h1><p class="mono-body">A simple Java game about making a guess, reading the clue, and narrowing the range. Three levels. One number.</p><div class="editorial-actions"><button id="playMenu" class="ink-btn" type="button">Play game ↗</button><button id="exitMenu" class="outline-btn" type="button">Exit</button></div></div>
    <div class="hero-object" aria-hidden="true"><span class="word-line word-upper">Number</span><span class="word-line word-lower">Guessing</span><div class="subject-wrap"><svg class="number-object" width="640" height="720" viewBox="0 0 640 720" role="img" aria-label="Three-dimensional question-mark number tile" xmlns="http://www.w3.org/2000/svg">
<path d="M70 150 440 18 580 112 580 515 210 670 70 570Z" fill="#DCD7CB" stroke="#1A1917" stroke-width="2"/>
<path d="M70 150 440 18 580 112 210 255Z" fill="#E7E3DA" stroke="#1A1917" stroke-width="2"/>
<path d="M210 255 580 112 580 515 210 670Z" fill="#C4BFB3" stroke="#1A1917" stroke-width="2"/>
<path d="M70 150 210 255 210 670 70 570Z" fill="#E7E3DA" stroke="#1A1917" stroke-width="2"/>
<path d="M233 272 554 147 554 496 233 630Z" fill="none" stroke="#1A1917" stroke-width="1.2" opacity=".48"/>
<path d="M95 190 185 258 185 608 95 539Z" fill="none" stroke="#1A1917" stroke-width="1.2" opacity=".35"/>
<text x="400" y="453" fill="#1A1917" font-family="Georgia,serif" font-size="244" text-anchor="middle" transform="rotate(-20 400 453)">?</text>
<text x="399" y="530" fill="#9B3418" font-family="monospace" letter-spacing="4" font-size="13" text-anchor="middle" transform="rotate(-20 399 530)">SECRET NUMBER</text>
<path d="M279 572 473 497" fill="none" stroke="#9B3418" stroke-width="2"/>
<path d="M120 337 164 370 M120 350 164 383 M120 363 164 396" stroke="#6E6A61" stroke-width="1.4"/>
</svg></div></div>
    <span class="hero-caption mono-label">Fig. 01 — the hidden value / Java game</span><a class="hero-scroll mono-label" href="#how">Scroll to explore ↓</a>
  </section>
  <section id="how" class="editorial-section section-drawing">
    <div class="section-copy reveal-block"><p class="eyebrow">02 / The rules</p><h2>One number.<br><em>Many clues.</em></h2><p class="mono-body">The game chooses one whole number within your difficulty range. Each attempt gives a clue about the distance and direction.</p>
      <dl class="rule-list"><div><dt>Input</dt><dd>A whole number</dd><dd>Integer</dd></div><div><dt>Close</dt><dd>One away from the answer</dd><dd>±1</dd></div><div><dt>Win</dt><dd>Guess equals secret number</dd><dd>Exact</dd></div></dl>
    </div>
    <figure class="drawing reveal-block"><svg viewBox="0 0 640 305" role="img" aria-labelledby="lineTitle"><title id="lineTitle">A scale drawing from 1 to 50 with example target 25 and guess 24</title>
      <g stroke="#1A1917" stroke-opacity=".16" stroke-width="1"><path d="M54 25V265 M586 25V265 M54 55H586 M54 245H586"/><path d="M54 145H586" stroke-dasharray="3 5"/></g>
      <path d="M54 145H586" stroke="#1A1917" stroke-width="2.5" fill="none"/>
      <g stroke="#1A1917" stroke-width="1"><path d="M54 136V154 M151.71 139V151 M260.29 139V151 M368.86 139V151 M477.43 139V151 M586 136V154"/></g>
      <g fill="#6E6A61" font-size="12" font-family="monospace" text-anchor="middle"><text x="54" y="180">1</text><text x="151.71" y="180">10</text><text x="260.29" y="180">20</text><text x="368.86" y="180">30</text><text x="477.43" y="180">40</text><text x="586" y="180">50</text></g>
      <path d="M303.71 145V93H194" stroke="#9B3418" stroke-width="1" fill="none"/><path d="M314.57 145V207H455" stroke="#1A1917" stroke-width="1" fill="none"/>
      <circle cx="303.71" cy="145" r="5" fill="#9B3418"/><circle cx="314.57" cy="145" r="5" stroke="#1A1917" fill="#E7E3DA" stroke-width="2"/>
      <g font-size="13" font-family="monospace"><text x="194" y="83" fill="#9B3418">GUESS 24</text><text x="455" y="225" text-anchor="end" fill="#1A1917">EXAMPLE 25</text></g>
      <path d="M303.71 121V109 M314.57 121V109 M303.71 115H314.57" stroke="#9B3418" stroke-width="1"/><text x="309.14" y="102" text-anchor="middle" font-size="10" font-family="monospace" fill="#9B3418">1</text>
    </svg><figcaption class="mono-label">Fig. 02 — 1–50 drawn to scale. Teaching example only.</figcaption></figure>
  </section>
  <section id="study" class="study-section">
    <div class="study-stage"><div class="study-heading"><p class="eyebrow">03 / A computed study</p><h2>Search by <em>halving.</em></h2><p class="mono-body">An example strategy: choose the midpoint, then narrow the interval. Scroll to see each of three attempts. Example answer 37, not a live game.</p><div class="study-controls"><button type="button" id="prevStudy" class="outline-btn">Previous</button><button type="button" id="nextStudy" class="outline-btn">Next</button></div></div>
      <div class="study-figure"><svg viewBox="0 0 640 340" role="img" aria-label="Example guessing sequence mapped to a real semicircular number scale"><path d="M95 265 A225 225 0 0 1 545 265" fill="none" stroke="#1A1917" stroke-opacity=".16" stroke-width="1"/><path d="M95 265H545" stroke="#1A1917" stroke-opacity=".16"/><path id="studyArc" d="" fill="none" stroke="#1A1917" stroke-width="3"/><g font-family="monospace" font-size="13" fill="#6E6A61"><text x="95" y="288" text-anchor="middle">1</text><text x="545" y="288" text-anchor="middle">100</text></g><path id="studyLeader" d="" stroke="#9B3418" stroke-width="1" fill="none"/><circle id="studyDot" cx="320" cy="40" r="7" fill="#9B3418"/><text id="studySvgValue" x="320" y="25" fill="#9B3418" text-anchor="middle" font-family="monospace" font-size="16">50</text></svg></div>
      <div class="study-readout"><div><span class="mono-label">Attempt</span><strong id="studyStep">1 / 3</strong></div><div><span class="mono-label">Search interval</span><strong id="studyRange">1–100</strong></div><div><span class="mono-label">Midpoint</span><strong id="studyGuess">50</strong></div><div><span class="mono-label">Clue</span><strong id="studyClue">Too high</strong></div></div>
    </div>
  </section>
  <section id="practice" class="editorial-section section-drawing">
    <div class="section-copy reveal-block"><p class="eyebrow">04 / Clues &amp; practice</p><h2>Read between<br><em>the numbers.</em></h2><p class="mono-body">The actual game uses the same clue rules at all difficulty levels. The distance thresholds change with the available range.</p></div>
    <dl class="rule-list reveal-block"><div><dt>Correct!</dt><dd>Guess matches the secret number.</dd><dd>Win</dd></div><div><dt>Close</dt><dd>Distance is one.</dd><dd>±1</dd></div><div><dt>Too low</dt><dd>Guess is below the target.</dd><dd>↑</dd></div><div><dt>Too high</dt><dd>Guess is above the target.</dd><dd>↓</dd></div><div><dt>Way too far</dt><dd>Distance meets the mode threshold.</dd><dd>10 / 20 / 100</dd></div></dl>
  </section>
  <section id="strategy" class="editorial-section section-drawing">
    <div class="section-copy reveal-block"><p class="eyebrow">05 / The strategy</p><h2>Make every<br><em>attempt count.</em></h2><p class="mono-body">Set a target within the clue's narrowed range, and try to win before your attempts run out. Score rewards accuracy and efficiency: unused attempts increase your reward.</p></div>
    <dl class="rule-list reveal-block"><div><dt>Formula</dt><dd>(Max attempts − attempts used + 1) × 100 × multiplier</dd><dd>Points</dd></div><div><dt>Best score</dt><dd>Highest score in the current session.</dd><dd>Max</dd></div><div><dt>Win streak</dt><dd>Consecutive rounds won.</dd><dd>Count</dd></div><div><dt>Privacy</dt><dd>Players have independent game sessions.</dd><dd>Local session</dd></div></dl>
  </section>
  <section id="modesSection" class="editorial-section modes-section">
    <div class="section-copy reveal-block"><p class="eyebrow">06 / The levels</p><h2>Choose your <em>challenge.</em></h2><p class="mono-body">The ranges, attempts and score multipliers below come from the actual Java game.</p></div>
    <div class="mode-table reveal-block" role="table" aria-label="Game mode rules"><div class="mode-row table-head" role="row"><span role="columnheader">Mode</span><span role="columnheader">Range</span><span role="columnheader">Attempts</span><span role="columnheader">Multiplier</span></div><div class="mode-row" role="row"><span role="cell" class="mode-name">Easy</span><span role="cell">1–50</span><span role="cell">10</span><span role="cell">1×</span></div><div class="mode-row" role="row"><span role="cell" class="mode-name">Medium</span><span role="cell">1–100</span><span role="cell">7</span><span role="cell">2×</span></div><div class="mode-row" role="row"><span role="cell" class="mode-name">Hard</span><span role="cell">1–500</span><span role="cell">8</span><span role="cell">4×</span></div></div>
  </section>
  <section id="close" class="editorial-section close-section">
    <div class="close-row reveal-block"><div><p class="eyebrow">07 / Ready?</p><h2>Trust your <em>next guess.</em></h2><p class="mono-body">No account needed. Your session begins when you press Play.</p></div><div class="editorial-actions"><button type="button" id="closePlay" class="ink-btn">Play game ↗</button><button type="button" id="closeExit" class="outline-btn">Exit</button></div></div>
    <footer class="footer-rule mono-label"><span>Number Guessing Game</span><span>Java / three difficulty modes</span></footer><div class="closing-wordmark" aria-hidden="true">Guessing<span>.</span></div>
  </section>
</div>
<section id="exitScreen" class="editorial-exit" aria-label="Exit game" hidden>
  <p class="eyebrow">Number Guessing Game</p><h2>Thanks for <em>playing.</em></h2><p class="mono-body">Close this tab, or go back to the start.</p><button type="button" id="returnMenu" class="ink-btn">Main menu ↗</button>
</section>
  <div id="gameScreen" class="mx-auto max-w-5xl px-4 sm:px-6 py-8 space-y-5" hidden>

    <!-- Header -->
    <header class="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
      <div class="flex items-center gap-3">
        <h1 class="text-lg font-semibold tracking-tight">Smart Number Guessing Game</h1>
        <span id="conn" class="inline-flex items-center gap-1.5 text-xs text-zinc-500">
          <span class="relative flex h-2 w-2">
            <span id="connPing" class="animate-ping absolute inline-flex h-full w-full rounded-full bg-emerald-400 opacity-60"></span>
            <span id="connDot" class="relative inline-flex h-2 w-2 rounded-full bg-emerald-500"></span>
          </span>
          <span id="connLabel">Java backend live</span>
        </span>
      </div>
      <button id="mainMenuBtn" type="button" class="home-link">Main Menu</button>
      <div id="modes" role="tablist" aria-label="Difficulty"
           class="inline-flex self-start rounded-full border border-zinc-200/80 bg-white p-1 shadow-xs">
        <button data-mode="Easy"   class="mode-btn rounded-full px-3.5 py-1.5 text-sm font-medium transition-colors focus-visible:outline-2 focus-visible:outline-zinc-900">Easy <span class="font-mono tabular-nums text-xs opacity-70">1–50</span></button>
        <button data-mode="Medium" class="mode-btn rounded-full px-3.5 py-1.5 text-sm font-medium transition-colors focus-visible:outline-2 focus-visible:outline-zinc-900">Medium <span class="font-mono tabular-nums text-xs opacity-70">1–100</span></button>
        <button data-mode="Hard"   class="mode-btn rounded-full px-3.5 py-1.5 text-sm font-medium transition-colors focus-visible:outline-2 focus-visible:outline-zinc-900">Hard <span class="font-mono tabular-nums text-xs opacity-70">1–500</span></button>
      </div>
    </header>

    <!-- Session strip -->
    <section class="grid grid-cols-2 md:grid-cols-4 gap-3" aria-label="Session statistics">
      <div class="rounded-xl border border-zinc-200/80 bg-white p-4 shadow-xs">
        <div class="text-xs text-zinc-500">Best score</div>
        <div id="mBest" class="mt-1 font-mono tabular-nums text-2xl font-semibold">0</div>
      </div>
      <div class="rounded-xl border border-zinc-200/80 bg-white p-4 shadow-xs">
        <div class="text-xs text-zinc-500">Win streak</div>
        <div id="mStreak" class="mt-1 font-mono tabular-nums text-2xl font-semibold">0</div>
      </div>
      <div class="rounded-xl border border-zinc-200/80 bg-white p-4 shadow-xs">
        <div class="text-xs text-zinc-500">Games won</div>
        <div class="mt-1 font-mono tabular-nums text-2xl font-semibold">
          <span id="mWon">0</span><span id="mPlayed" class="text-base font-normal text-zinc-400">/0</span>
        </div>
      </div>
      <div class="rounded-xl border border-zinc-200/80 bg-white p-4 shadow-xs">
        <div class="text-xs text-zinc-500">Remaining attempts</div>
        <div id="mLeft" class="mt-1 font-mono tabular-nums text-2xl font-semibold">0</div>
        <div id="attemptBar" class="mt-2 flex gap-1" aria-hidden="true"></div>
      </div>
    </section>

    <!-- Workspace -->
    <main class="grid gap-5 lg:grid-cols-2">

      <!-- Guess console -->
      <section class="rounded-2xl border border-zinc-200/80 bg-white p-6 shadow-xs flex flex-col gap-5" aria-label="Guess console">
        <div class="flex justify-center">
          <span id="rangeBadge" class="rounded-full border border-zinc-200/80 bg-zinc-50 px-3 py-1 text-sm text-zinc-500"></span>
        </div>

        <div>
          <label for="guessInput" class="sr-only">Your guess</label>
          <input id="guessInput" type="text" inputmode="numeric" autocomplete="off" disabled placeholder="—"
                 class="w-full rounded-xl border border-zinc-200 bg-white py-5 text-center font-mono tabular-nums text-5xl font-medium text-zinc-900 placeholder:text-zinc-300 focus:border-zinc-900 focus:outline-none focus:ring-4 focus:ring-zinc-900/5 disabled:bg-zinc-50 disabled:text-zinc-400" />
          <div id="errorBox" role="alert" class="hidden mt-3 rounded-lg border border-rose-200 bg-rose-50 px-3.5 py-2.5 text-sm text-rose-700"></div>
        </div>

        <button id="guessBtn" disabled class="rounded-xl bg-zinc-900 px-4 py-3 text-sm font-medium text-white transition-colors hover:bg-zinc-800 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-zinc-900 disabled:opacity-40 disabled:cursor-not-allowed">
          Submit guess
        </button>

        <div id="hintBanner" class="rounded-xl border border-zinc-200/80 bg-zinc-50 px-4 py-3.5">
          <div class="text-xs text-zinc-500">Latest clue</div>
          <div id="hintText" class="mt-0.5 text-lg font-medium text-zinc-400">Make your first guess</div>
        </div>

        <div id="resultBanner" class="hidden rounded-xl border px-4 py-4">
          <div id="resultTitle" class="text-base font-semibold"></div>
          <div id="resultBody" class="mt-1 text-sm"></div>
          <button id="againBtn" class="mt-4 rounded-lg bg-zinc-900 px-4 py-2.5 text-sm font-medium text-white transition-colors hover:bg-zinc-800 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-zinc-900">Play again</button>
          <button id="resultMenu" type="button" class="home-link mt-4 ml-2">Main Menu</button>
        </div>
      </section>

      <!-- Attempt log -->
      <section class="rounded-2xl border border-zinc-200/80 bg-white p-6 shadow-xs" aria-label="Attempt log">
        <div class="flex items-baseline justify-between">
          <h2 class="text-sm font-semibold">Attempt log</h2>
          <span id="logCount" class="font-mono tabular-nums text-xs text-zinc-500"></span>
        </div>
        <ol id="log" class="mt-4 space-y-2"></ol>
        <p id="logEmpty" class="mt-4 rounded-lg border border-dashed border-zinc-200 px-4 py-8 text-center text-sm text-zinc-500">
          Your guesses will appear here as you play.
        </p>
      </section>
    </main>
  </div>

<script>
(() => {
  const $ = (id) => document.getElementById(id);
  const input = $('guessInput'), errorBox = $('errorBox');
  let state = null;
  let sessionToken = null;
  let busy = false;

  async function api(path, method = 'GET', body) {
    const res = await fetch(path, {
      method,
      headers: {
        'Content-Type': 'application/json',
        ...(sessionToken ? { 'X-Game-Session': sessionToken } : {})
      },
      body: body ? JSON.stringify(body) : undefined
    });
    const data = await res.json();
    if (!res.ok) throw new Error(data.error || 'Request failed');
    sessionToken = res.headers.get('X-Game-Session') || sessionToken;
    return data;
  }

  function setConnection(ok) {
    $('connDot').className = 'relative inline-flex h-2 w-2 rounded-full ' + (ok ? 'bg-emerald-500' : 'bg-rose-500');
    $('connPing').className = 'absolute inline-flex h-full w-full rounded-full opacity-60 ' + (ok ? 'animate-ping bg-emerald-400' : 'bg-rose-400');
    $('connLabel').textContent = ok ? 'Java backend live' : 'Backend unreachable';
  }

  function showError(msg) {
    errorBox.textContent = msg;
    errorBox.classList.remove('hidden');
    input.classList.remove('shake'); void input.offsetWidth; input.classList.add('shake');
  }
  function clearError() { errorBox.classList.add('hidden'); errorBox.textContent = ''; }

  function hintState(hint) { return /correct/i.test(hint) ? 'correct' : /close/i.test(hint) ? 'close' : 'neutral'; }
  function pillClass(hint) {
    if (/correct/i.test(hint)) return 'bg-emerald-50 text-emerald-700 border-emerald-200';
    if (/close/i.test(hint)) return 'bg-amber-50 text-amber-700 border-amber-200';
    return 'bg-zinc-100 text-zinc-600 border-zinc-200';
  }

  function render() {
    const { game: g, stats: s } = state;

    // Mode switcher
    document.querySelectorAll('.mode-btn').forEach((b) => {
      const active = b.dataset.mode === g.mode;
      b.className = 'mode-btn rounded-full px-3.5 py-1.5 text-sm font-medium transition-colors focus-visible:outline-2 focus-visible:outline-zinc-900 ' +
        (active ? 'bg-zinc-900 text-white' : 'text-zinc-600 hover:text-zinc-900');
      b.setAttribute('aria-selected', active);
    });

    // Metrics
    $('mBest').textContent = s.highScore;
    $('mStreak').textContent = s.streak;
    $('mWon').textContent = s.gamesWon;
    $('mPlayed').textContent = '/' + s.gamesPlayed;
    $('mLeft').textContent = g.remainingAttempts;
    $('attemptBar').innerHTML = Array.from({ length: g.maxAttempts }, (_, i) =>
      `<span class="h-1.5 flex-1 rounded-full transition-colors ${i < g.remainingAttempts ? 'bg-zinc-900' : 'bg-zinc-200'}"></span>`
    ).join('');

    // Console
    $('rangeBadge').innerHTML = `Guess a number between <span class="font-mono tabular-nums text-zinc-900">${g.min}</span> and <span class="font-mono tabular-nums text-zinc-900">${g.max}</span>`;
    input.disabled = g.gameOver;
    $('guessBtn').disabled = g.gameOver;

    // Latest hint
    const last = g.history[g.history.length - 1];
    const hb = $('hintBanner'), ht = $('hintText');
    hb.dataset.state = last ? hintState(last.hint) : 'neutral';
    if (last) {
      ht.textContent = last.hint;
      hb.className = 'rounded-xl border px-4 py-3.5 ' + (/correct/i.test(last.hint) ? 'border-emerald-200 bg-emerald-50' : /close/i.test(last.hint) ? 'border-amber-200 bg-amber-50' : 'border-zinc-200/80 bg-zinc-50');
      ht.className = 'mt-0.5 text-lg font-medium ' + (/correct/i.test(last.hint) ? 'text-emerald-700' : /close/i.test(last.hint) ? 'text-amber-700' : 'text-zinc-900');
    } else {
      ht.textContent = 'Make your first guess';
      hb.className = 'rounded-xl border border-zinc-200/80 bg-zinc-50 px-4 py-3.5';
      ht.className = 'mt-0.5 text-lg font-medium text-zinc-400';
    }

    // Result banner
    const rb = $('resultBanner');
    rb.dataset.state = g.won ? 'correct' : 'neutral';
    if (g.gameOver) {
      rb.classList.remove('hidden');
      if (g.won) {
        rb.className = 'rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-4';
        $('resultTitle').className = 'text-base font-semibold text-emerald-800';
        $('resultBody').className = 'mt-1 text-sm text-emerald-700';
        $('resultTitle').textContent = `You got it in ${g.attemptsUsed} ${g.attemptsUsed === 1 ? 'attempt' : 'attempts'}`;
        $('resultBody').innerHTML = `The number was <span class="font-mono tabular-nums font-semibold">${g.target}</span>. Round score <span class="font-mono tabular-nums font-semibold">${g.score}</span>.`;
      } else {
        rb.className = 'rounded-xl border border-rose-200 bg-rose-50 px-4 py-4';
        $('resultTitle').className = 'text-base font-semibold text-rose-800';
        $('resultBody').className = 'mt-1 text-sm text-rose-700';
        $('resultTitle').textContent = 'Out of attempts';
        $('resultBody').innerHTML = `The number was <span class="font-mono tabular-nums font-semibold">${g.target}</span>.`;
      }
    } else {
      rb.classList.add('hidden');
    }

    // Attempt log
    $('logCount').textContent = `${g.attemptsUsed} / ${g.maxAttempts}`;
    $('logEmpty').classList.toggle('hidden', g.history.length > 0);
    const log = $('log');
    log.innerHTML = '';
    g.history.forEach((r) => {
      const li = document.createElement('li');
      li.className = 'flex items-center gap-3 rounded-lg border border-zinc-200/80 px-3 py-2.5';
      const badge = document.createElement('span');
      badge.className = 'font-mono tabular-nums text-xs rounded-md bg-zinc-100 px-2 py-1 text-zinc-600';
      badge.textContent = '#' + r.attempt;
      const num = document.createElement('span');
      num.className = 'font-mono tabular-nums text-base font-medium';
      num.textContent = r.guess;
      const pill = document.createElement('span');
      pill.className = 'ml-auto rounded-full border px-2.5 py-0.5 text-xs font-medium ' + pillClass(r.hint);
      pill.textContent = r.hint;
      pill.dataset.state = hintState(r.hint);
      li.append(badge, num, pill);
      log.appendChild(li);
    });

    if (!g.gameOver) input.focus();
  }

  async function load() {
    busy = true;
    try { state = await api('/api/state'); setConnection(true); render(); }
    catch (e) { setConnection(false); showError(e.message || 'Could not connect to the Java backend.'); }
    finally { busy = false; }
  }

  async function startGame(mode) {
    if (!state || busy) return;
    busy = true;
    clearError(); input.value = '';
    try { state = await api('/api/start', 'POST', { mode }); setConnection(true); render(); }
    catch (e) {
      if (e instanceof TypeError) setConnection(false);
      showError(e.message);
    } finally { busy = false; }
  }

  async function submit() {
    if (!state || busy || state.game.gameOver) return;
    busy = true;
    clearError();
    try {
      state = await api('/api/guess', 'POST', { guess: input.value.trim() });
      setConnection(true);
      input.value = '';
      render();
    } catch (e) {
      if (e instanceof TypeError) setConnection(false);
      showError(e.message);
      input.select();
    } finally { busy = false; }
  }

  document.querySelectorAll('.mode-btn').forEach((b) => b.addEventListener('click', () => startGame(b.dataset.mode)));
  $('guessBtn').addEventListener('click', submit);
  $('againBtn').addEventListener('click', () => startGame(state.game.mode));
  input.addEventListener('keydown', (e) => { if (e.key === 'Enter') { e.preventDefault(); submit(); } });
  input.addEventListener('input', clearError);

  function showMenu() {
    if (busy) return;
    $('gameScreen').hidden = true;
    $('exitScreen').hidden = true;
    $('mainMenu').hidden = false;
    window.scrollTo(0,0);
    $('playMenu').focus({preventScroll:true});
    queueScroll();
  }
  $('playMenu').addEventListener('click', async () => {
    if (busy) return;
    $('mainMenu').hidden = true;
    $('exitScreen').hidden = true;
    $('gameScreen').hidden = false;
    window.scrollTo(0,0);
    clearError();
    if (!state) await load();
    else if (state.game.gameOver) await startGame(state.game.mode);
    else render();
    if (!state) { showError('Unable to load the game. Return to the Main Menu and try Play again.'); }
  });
  $('mainMenuBtn').addEventListener('click', showMenu);
  $('resultMenu').addEventListener('click', showMenu);
  $('exitMenu').addEventListener('click', () => {
    if (busy) return;
    state = null;
    sessionToken = null;
    input.value = '';
    input.disabled = true;
    $('guessBtn').disabled = true;
    $('mainMenu').hidden = true;
    $('gameScreen').hidden = true;
    $('exitScreen').hidden = false;
    window.scrollTo(0,0);
    $('returnMenu').focus();
  });
  $('returnMenu').addEventListener('click', showMenu);

  // Scroll-linked illustration from a named teaching model, never the live target.
  const exampleTarget=37, exampleStates=[];
  let low=1, high=100;
  while(low<=high){
    const midpoint=Math.floor((low+high)/2);
    const clue=midpoint===exampleTarget?'Correct!':midpoint<exampleTarget?'Too low':'Too high';
    exampleStates.push({low,high,midpoint,clue});
    if(midpoint===exampleTarget)break;
    if(midpoint<exampleTarget)low=midpoint+1;else high=midpoint-1;
  }
  const reduceMotion=window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  const arcPoint = n => {const angle=Math.PI*(100-n)/99;return {x:320+225*Math.cos(angle),y:265-225*Math.sin(angle)};};
  let studyIndex=0;
  function drawExample(index){
    studyIndex=index;
    $('prevStudy').disabled=index===0;$('nextStudy').disabled=index===exampleStates.length-1;
    const s=exampleStates[index],a=arcPoint(s.low),b=arcPoint(s.high),m=arcPoint(s.midpoint);
    $('studyStep').textContent=(index+1)+' / '+exampleStates.length;
    $('studyRange').textContent=s.low+'–'+s.high;
    $('studyGuess').textContent=s.midpoint;
    $('studyClue').textContent=s.clue;
    $('studyArc').setAttribute('d',s.low===s.high?'M '+a.x+' '+a.y:'M '+a.x+' '+a.y+' A 225 225 0 0 1 '+b.x+' '+b.y);
    $('studyDot').setAttribute('cx',m.x);$('studyDot').setAttribute('cy',m.y);
    $('studyLeader').setAttribute('d','M '+m.x+' '+m.y+' v -18');
    $('studySvgValue').setAttribute('x',m.x);$('studySvgValue').setAttribute('y',Math.max(16,m.y-24));
    $('studySvgValue').textContent=s.midpoint;
  }
  drawExample(0);
  function changeStudy(index){
    index=Math.max(0,Math.min(exampleStates.length-1,index));
    if(reduceMotion){drawExample(index);return;}
    const el=$('study');const span=Math.max(1,el.offsetHeight-window.innerHeight+60);
    window.scrollTo({top:window.scrollY+el.getBoundingClientRect().top-60+span*(index+.45)/exampleStates.length,behavior:'smooth'});
  }
  $('prevStudy').addEventListener('click',()=>changeStudy(studyIndex-1));$('nextStudy').addEventListener('click',()=>changeStudy(studyIndex+1));
  let framePending=false;
  function updateScroll(){
    framePending=false;
    if($('mainMenu').hidden)return;
    const h=document.querySelector('.editorial-hero');
    const progress=Math.max(0,Math.min(1,(60-h.getBoundingClientRect().top)/Math.max(h.offsetHeight,1)));
    if(!reduceMotion){
      const obj=document.querySelector('.hero-object');
      obj.style.setProperty('--hero-shift',(20*progress)+'vh');
      obj.style.setProperty('--subject-shift',(24*progress)+'vh');
      obj.style.setProperty('--subject-scale',String(1+.08*progress));
      obj.style.setProperty('--hero-out',(5*progress)+'vw');
      const study=$('study'), rect=study.getBoundingClientRect(), span=Math.max(1,study.offsetHeight-window.innerHeight+60);
      const p=Math.max(0,Math.min(1,(60-rect.top)/span));
      drawExample(Math.min(exampleStates.length-1,Math.floor(p*exampleStates.length)));
    }
  }
  function queueScroll(){if(!framePending){framePending=true;requestAnimationFrame(updateScroll);}}
  if(!reduceMotion){
    document.documentElement.classList.add('reveal-ready');
    requestAnimationFrame(()=>{document.querySelector('.hero-object').classList.add('revealed');queueScroll();});
    if('IntersectionObserver' in window){
      const observer=new IntersectionObserver(entries=>entries.forEach(entry=>{if(entry.isIntersecting){entry.target.classList.add('revealed');observer.unobserve(entry.target);}}),{threshold:0.1});
      document.querySelectorAll('.reveal-block').forEach(el=>observer.observe(el));
    }else document.querySelectorAll('.reveal-block').forEach(el=>el.classList.add('revealed'));
    window.addEventListener('scroll',queueScroll,{passive:true});window.addEventListener('resize',queueScroll);
  }
  $('navToggle').addEventListener('click',()=>{const open=$('navLinks').classList.toggle('open');$('navToggle').setAttribute('aria-expanded',String(open));});
  document.querySelectorAll('#navLinks a').forEach(a=>a.addEventListener('click',()=>{$('navLinks').classList.remove('open');$('navToggle').setAttribute('aria-expanded','false');}));
  $('navPlay').addEventListener('click',()=>{$('navLinks').classList.remove('open');$('navToggle').setAttribute('aria-expanded','false');$('playMenu').click();});
  $('closePlay').addEventListener('click',()=>$('playMenu').click());
  $('closeExit').addEventListener('click',()=>$('exitMenu').click());

})();
</script>
</body>
</html>
""";

    public static void main(String[] args) throws IOException {
        if (args.length > 1) {
            throw new IllegalArgumentException("Usage: java App [port]");
        }
        String configuredPort = args.length == 0 ? System.getenv("PORT") : args[0];
        int port = configuredPort == null || configuredPort.isBlank()
                ? PORT : Integer.parseInt(configuredPort);
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("Port must be between 1 and 65535.");
        }
        String configuredHost = System.getenv("APP_HOST");
        String host = configuredHost == null || configuredHost.isBlank()
                ? "127.0.0.1" : configuredHost;
        HttpServer server = HttpServer.create(
                new InetSocketAddress(InetAddress.getByName(host), port), 0);
        server.createContext("/", App::handleRoot);
        server.createContext("/api/state", ex -> api(ex, "GET", body -> playerSession(ex, true).game.stateJson()));
        server.createContext("/api/start", ex -> api(ex, "POST", body -> {
            GameService game = playerSession(ex, false).game;
            synchronized (game) {
                game.startGame(extract(body, "mode"));
                return game.stateJson();
            }
        }));
        server.createContext("/api/guess", ex -> api(ex, "POST", body -> {
            String raw = extract(body, "guess");
            int guess;
            try {
                guess = Integer.parseInt(raw == null ? "" : raw.trim());
            } catch (NumberFormatException e) {
                throw new InvalidGuessException("Guess must be a whole number.");
            }
            GameService game = playerSession(ex, false).game;
            synchronized (game) {
                game.submitGuess(guess);
                return game.stateJson();
            }
        }));
        server.start();
        Runtime.getRuntime().addShutdownHook(new Thread(() -> server.stop(0)));
        System.out.println("Smart Number Guessing Game running at http://" + host + ":" + port);
    }

    @FunctionalInterface
    private interface Action { String run(String body) throws InvalidGuessException; }

    private static void handleRoot(HttpExchange ex) throws IOException {
        if (!ex.getRequestURI().getPath().equals("/")) {
            send(ex, 404, "application/json; charset=UTF-8", "{\"error\":\"Not found\"}");
            return;
        }
        if (!ex.getRequestMethod().equals("GET")) {
            send(ex, 405, "application/json; charset=UTF-8", "{\"error\":\"Method not allowed\"}");
            return;
        }
        byte[] html = INDEX_HTML.getBytes(StandardCharsets.UTF_8);
        send(ex, 200, "text/html; charset=UTF-8", html);
    }

    private static void api(HttpExchange ex, String method, Action action) throws IOException {
        try {
            if (!ex.getRequestMethod().equals(method)) {
                send(ex, 405, "application/json; charset=UTF-8", "{\"error\":\"Method not allowed\"}");
                return;
            }
            String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            send(ex, 200, "application/json; charset=UTF-8", action.run(body));
        } catch (InvalidGuessException e) {
            send(ex, 400, "application/json; charset=UTF-8",
                 "{\"error\":\"" + GameMode.jsonEscape(e.getMessage()) + "\"}");
        } catch (Exception e) {
            System.err.println("Request failed: " + e.getMessage());
            e.printStackTrace(System.err);
            send(ex, 500, "application/json; charset=UTF-8", "{\"error\":\"Internal server error\"}");
        }
    }

    /** Minimal JSON field reader: handles "key":"text" and "key":123. */
    private static String extract(String json, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*(?:\"([^\"]*)\"|([^,}\\s]+))").matcher(json);
        if (!m.find()) return null;
        return m.group(1) != null ? m.group(1) : m.group(2);
    }

    private static void send(HttpExchange ex, int status, String type, String body) throws IOException {
        send(ex, status, type, body.getBytes(StandardCharsets.UTF_8));
    }

    private static void send(HttpExchange ex, int status, String type, byte[] bytes) throws IOException {
        ex.getResponseHeaders().set("Content-Type", type);
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(bytes); }
    }
}

/** Custom checked exception for any guess/request the game cannot accept. */
class InvalidGuessException extends Exception {
    public InvalidGuessException(String message) {
        super(message);
    }
}

/** Immutable record of a single attempt in a round. */
final class GuessRecord {
    private final int attemptNumber;
    private final int guessedValue;
    private final String hint;

    public GuessRecord(int attemptNumber, int guessedValue, String hint) {
        this.attemptNumber = attemptNumber;
        this.guessedValue = guessedValue;
        this.hint = hint;
    }

    public int getAttemptNumber() { return attemptNumber; }
    public int getGuessedValue()  { return guessedValue; }
    public String getHint()       { return hint; }

    public String toJson() {
        return "{\"attempt\":" + attemptNumber
             + ",\"guess\":" + guessedValue
             + ",\"hint\":\"" + GameMode.jsonEscape(hint) + "\"}";
    }
}

/**
 * Abstract base class: owns all round state (encapsulated) and the shared
 * template logic in submitGuess(). Subclasses supply their scoring rules.
 */
abstract class GameMode {
    private static final SecureRandom RNG = new SecureRandom();

    private final String modeName;
    private final int minRange;
    private final int maxRange;
    private final int maxAttempts;
    private final int targetNumber;
    private int attemptsUsed;
    private boolean won;
    private boolean gameOver;
    private final List<GuessRecord> guessHistory = new ArrayList<>();

    protected GameMode(String modeName, int minRange, int maxRange, int maxAttempts) {
        this.modeName = modeName;
        this.minRange = minRange;
        this.maxRange = maxRange;
        this.maxAttempts = maxAttempts;
        this.targetNumber = minRange + RNG.nextInt(maxRange - minRange + 1);
    }

    // ---- Abstract hooks (Abstraction) ----
    static String incorrectGuessHint(int guess, int target, int min, int max) {
        int distance = Math.abs(guess - target);
        if (distance == 1) return "You're close!";
        boolean far = distance >= Math.max(5, (max - min + 5) / 5);
        if (guess > target) return far ? "Way too high" : "Too high";
        return far ? "Way too low" : "Too low";
    }
    abstract int calculateScore();

    // ---- Template method shared by every mode ----
    public final GuessRecord submitGuess(int guess) throws InvalidGuessException {
        if (gameOver) {
            throw new InvalidGuessException("This round has ended. Start a new game to keep playing.");
        }
        if (guess < minRange || guess > maxRange) {
            throw new InvalidGuessException("Enter a number between " + minRange + " and " + maxRange + ".");
        }
        attemptsUsed++;
        String hint;
        if (guess == targetNumber) {
            won = true;
            gameOver = true;
            hint = "Correct!";
        } else {
            hint = incorrectGuessHint(guess, targetNumber, minRange, maxRange);
            if (attemptsUsed >= maxAttempts) {
                gameOver = true;
            }
        }
        GuessRecord record = new GuessRecord(attemptsUsed, guess, hint);
        guessHistory.add(record);
        return record;
    }

    // ---- Protected helpers so subclasses never see targetNumber directly ----
    protected final int baseScore()                   { return (maxAttempts - attemptsUsed + 1) * 100; }

    // ---- Public read-only accessors ----
    public String getModeName()      { return modeName; }
    public int getMinRange()         { return minRange; }
    public int getMaxRange()         { return maxRange; }
    public int getMaxAttempts()      { return maxAttempts; }
    public int getAttemptsUsed()     { return attemptsUsed; }
    public int getRemainingAttempts(){ return maxAttempts - attemptsUsed; }
    public boolean isWon()           { return won; }
    public boolean isGameOver()      { return gameOver; }
    public List<GuessRecord> getGuessHistory() { return Collections.unmodifiableList(guessHistory); }

    /** Returns the target only once the round is over; otherwise null. */
    public Integer getTargetNumber() { return gameOver ? targetNumber : null; }

    public String toJson() {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"mode\":\"").append(jsonEscape(modeName)).append('"')
          .append(",\"min\":").append(minRange)
          .append(",\"max\":").append(maxRange)
          .append(",\"maxAttempts\":").append(maxAttempts)
          .append(",\"attemptsUsed\":").append(attemptsUsed)
          .append(",\"remainingAttempts\":").append(getRemainingAttempts())
          .append(",\"won\":").append(won)
          .append(",\"gameOver\":").append(gameOver)
          .append(",\"target\":").append(gameOver ? String.valueOf(targetNumber) : "null")
          .append(",\"score\":").append(calculateScore())
          .append(",\"history\":[");
        for (int i = 0; i < guessHistory.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(guessHistory.get(i).toJson());
        }
        sb.append("]}");
        return sb.toString();
    }

    static String jsonEscape(String s) {
        StringBuilder sb = new StringBuilder();
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"':  sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n");  break;
                case '\r': sb.append("\\r");  break;
                case '\t': sb.append("\\t");  break;
                default:
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
            }
        }
        return sb.toString();
    }
}

/** Easy: 1-50, 10 attempts, 1x score. */
class EasyMode extends GameMode {
    public EasyMode() { super("Easy", 1, 50, 10); }

    @Override
    int calculateScore() { return isWon() ? baseScore() * 1 : 0; }
}

/** Medium: 1-100, 7 attempts, 2x score. */
class MediumMode extends GameMode {
    public MediumMode() { super("Medium", 1, 100, 7); }

    @Override
    int calculateScore() { return isWon() ? baseScore() * 2 : 0; }
}

/** Hard: 1-500, 8 attempts, 4x score. */
class HardMode extends GameMode {
    public HardMode() { super("Hard", 1, 500, 8); }

    @Override
    int calculateScore() { return isWon() ? baseScore() * 4 : 0; }
}

/** Holds the active game (runtime polymorphism) and session statistics. */
class GameService {
    private GameMode currentGame;
    private int gamesPlayed;
    private int gamesWon;
    private int currentStreak;
    private int highScore;

    public GameService() {
        currentGame = new MediumMode();
    }

    public synchronized void startGame(String mode) throws InvalidGuessException {
        if (mode == null) throw new InvalidGuessException("Mode is required: Easy, Medium or Hard.");
        switch (mode.trim().toLowerCase()) {
            case "easy":   currentGame = new EasyMode();   break;
            case "medium": currentGame = new MediumMode(); break;
            case "hard":   currentGame = new HardMode();   break;
            default: throw new InvalidGuessException("Unknown mode '" + mode + "'. Use Easy, Medium or Hard.");
        }
    }

    public synchronized void submitGuess(int guess) throws InvalidGuessException {
        if (currentGame == null) throw new InvalidGuessException("No active game. Start a new game first.");
        currentGame.submitGuess(guess);
        if (currentGame.isGameOver()) {
            gamesPlayed++;
            if (currentGame.isWon()) {
                gamesWon++;
                currentStreak++;
                highScore = Math.max(highScore, currentGame.calculateScore());
            } else {
                currentStreak = 0;
            }
        }
    }

    public synchronized String stateJson() {
        return "{\"game\":" + (currentGame == null ? "null" : currentGame.toJson())
             + ",\"stats\":{\"gamesPlayed\":" + gamesPlayed
             + ",\"gamesWon\":" + gamesWon
             + ",\"streak\":" + currentStreak
             + ",\"highScore\":" + highScore + "}}";
    }
}




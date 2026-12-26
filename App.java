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
  <link href="https://fonts.googleapis.com/css2?family=Inter:wght@400;500;600;700&family=Geist+Mono:wght@400;500;600&display=swap" rel="stylesheet" />
  <script src="https://cdn.jsdelivr.net/npm/@tailwindcss/browser@4"></script>
  <style type="text/tailwindcss">
    @theme {
      --font-sans: 'Inter', ui-sans-serif, system-ui, sans-serif;
      --font-mono: 'Geist Mono', ui-monospace, SFMono-Regular, monospace;
    }
  </style>
  <style>

    [hidden] { display:none !important; }
    .opening-screen { position:relative; display:grid; place-items:center; min-height:100vh; min-height:100svh; overflow:hidden; padding:24px; background:#101c35; color:#fff; isolation:isolate; font-family:system-ui,sans-serif; }
    .opening-screen::before { content:""; position:absolute; inset:0; z-index:-2; background:radial-gradient(ellipse at 50% 40%,#213f66 0%,#101c35 70%); }
    .float-field { position:absolute; inset:0; z-index:-1; pointer-events:none; overflow:hidden; }
    .float-num { position:absolute; font-weight:700; font-family:ui-monospace,monospace; color:#b7d7fc; opacity:.20; font-size:clamp(24px,5vw,72px); animation:float-numbers 9s ease-in-out infinite alternate; }
    @keyframes float-numbers { from { transform:translateY(-14px) rotate(-5deg); } to { transform:translateY(25px) rotate(6deg); } }
    .opening-card { width:min(100%,430px); padding:38px 30px; text-align:center; background:#132641; border:1px solid #345274; border-radius:24px; box-shadow:0 24px 48px #08111e80; }
    .menu-kicker { font-size:11px; color:#a6c5e8; font-weight:650; letter-spacing:.19em; text-transform:uppercase; }
    .menu-title { font-size:clamp(36px,7vw,56px); font-weight:760; line-height:1.04; margin:17px 0 12px; letter-spacing:-.045em; }
    .menu-sub { color:#b6cce5; font-size:15px; line-height:1.5; margin:0 0 27px; }
    .menu-buttons { display:grid; gap:12px; }
    .menu-btn { display:block; width:100%; border:1px solid #4c6f98; border-radius:11px; padding:14px 20px; font-size:17px; font-weight:650; cursor:pointer; color:#eef6ff; background:transparent; transition:background .18s,transform .18s; }
    .menu-btn:hover { background:#28466d; transform:translateY(-2px); }
    .menu-btn:focus-visible { outline:3px solid #a4dbff; outline-offset:3px; }
    .menu-btn:disabled { cursor:wait; opacity:.65; transform:none; }
    .menu-primary { background:#e2f0ff; color:#122844; border-color:#e2f0ff; }
    .menu-primary:hover { background:#bddfff; }
    .menu-foot { color:#a4bbd7; font-size:12px; margin:20px 0 0; }
    .home-link { border:1px solid #d5dbe3; border-radius:9px; padding:8px 13px; font-size:13px; font-weight:650; color:#2c405c; background:white; cursor:pointer; }
    .home-link:hover { background:#edf4fd; }
    @media (prefers-reduced-motion: reduce) { .float-num { animation:none !important; } .menu-btn:hover { transform:none; } }

    @keyframes shake { 0%,100%{transform:translateX(0)} 25%{transform:translateX(-4px)} 75%{transform:translateX(4px)} }
    .shake { animation: shake .25s ease-in-out; }
    input[type=number]::-webkit-inner-spin-button, input[type=number]::-webkit-outer-spin-button { -webkit-appearance: none; margin: 0; }
    @media (prefers-reduced-motion: reduce) { .shake, .animate-ping { animation: none !important; } }

    /* Dark Tech presentation: visual-only changes; Java game logic is unchanged. */
    :root { color-scheme:dark; --tech-black:#000; --tech-card:#0a0a0a; --tech-line:rgba(255,255,255,.145); --tech-muted:#999999; --tech-blue:#52a8ff; --tech-green:#62c073; --tech-white:#ededed; --tech-mono:'Geist Mono',ui-monospace,SFMono-Regular,Consolas,monospace; }
    * { box-sizing:border-box; }
    body { margin:0; background:#000 !important; color:#ededed !important; font-family:'Inter Display','Inter',system-ui,sans-serif; }
    .opening-screen { background:#000; font-family:'Inter Display','Inter',system-ui,sans-serif; }
    .opening-screen::before { background:radial-gradient(ellipse at 50% 38%,rgba(82,168,255,.095),transparent 60%),#000; }
    .float-num { color:#999999; opacity:.16; font-family:var(--tech-mono); font-weight:500; }
    .float-num:nth-child(3n) { color:#52a8ff; opacity:.23; }
    .opening-card { width:min(100%,440px); border:1px solid var(--tech-line); border-radius:0; background:#0a0a0a; box-shadow:none; padding:40px 32px; }
    .menu-kicker { display:inline-flex; border-radius:100px; padding:5px 10px; background:#1f1f1f; color:#999999; gap:6px; align-items:center; font-family:var(--tech-mono); font-size:11px; line-height:1.4; letter-spacing:0; }
    .menu-kicker::before { content:""; height:6px; width:6px; border-radius:100px; background:#62c073; }
    .menu-title { font-size:clamp(38px,8vw,60px); font-weight:500; letter-spacing:-.055em; line-height:1.03; color:#ededed; }
    .menu-sub { color:#999999; font-size:15px; }
    .menu-btn,.home-link { border-radius:0 !important; border:1px solid var(--tech-line); font-weight:500; transform:none !important; color:#ededed; background:#0a0a0a; }
    .menu-btn:hover,.home-link:hover { background:#1f1f1f; border-color:#52a8ff; }
    .menu-primary { background:#fff; color:#121212; border-color:#fff; }
    .menu-primary:hover { background:#ededed; border-color:#fff; }
    .menu-btn:focus-visible,.home-link:focus-visible,#gameScreen button:focus-visible { outline:2px solid #52a8ff !important; outline-offset:3px; }
    .menu-foot { color:#999999; font-family:var(--tech-mono); font-size:11px; }
    #gameScreen { max-width:1100px; font-family:'Inter Display','Inter',system-ui,sans-serif; }
    #gameScreen h1,#gameScreen h2 { color:#ededed; font-weight:500; letter-spacing:-.035em; }
    #gameScreen h1 { font-size:clamp(20px,2.4vw,29px); }
    #gameScreen h2 { font-size:16px; }
    #gameScreen header { align-items:center; }
    #gameScreen [aria-label="Session statistics"] > div,#gameScreen main > section { background:#0a0a0a !important; border:1px solid var(--tech-line) !important; border-radius:0 !important; box-shadow:none !important; }
    #gameScreen [aria-label="Session statistics"] > div > div:first-child,#gameScreen #logCount,#gameScreen #logEmpty,#gameScreen #connLabel { color:#999999 !important; font-family:var(--tech-mono); font-size:12px; }
    #gameScreen [aria-label="Session statistics"] > div > div:nth-child(2) { font-family:var(--tech-mono) !important; color:#ededed !important; font-weight:500; font-size:clamp(22px,3.4vw,36px); letter-spacing:-.05em; }
    #gameScreen #mPlayed { color:#999999 !important; }
    #gameScreen #modes { background:#0a0a0a !important; border:1px solid var(--tech-line) !important; border-radius:0 !important; padding:3px; }
    #gameScreen .mode-btn { border-radius:0 !important; color:#999999 !important; background:transparent !important; font-weight:500; }
    #gameScreen .mode-btn[aria-selected="true"] { background:#1f1f1f !important; color:#52a8ff !important; outline:1px solid rgba(82,168,255,.35); }
    #gameScreen .mode-btn:hover { color:#ededed !important; }
    #gameScreen button { border-radius:0 !important; }
    #gameScreen #submitBtn,#gameScreen #guessBtn,#gameScreen #againBtn { background:#fff !important; color:#121212 !important; font-weight:500; border:1px solid #fff; }
    #gameScreen #guessBtn:hover,#gameScreen #againBtn:hover { background:#ededed !important; }
    #gameScreen #guessBtn:disabled { opacity:.38; }
    #gameScreen #conn { background:#1f1f1f; padding:5px 10px; border-radius:100px; white-space:nowrap; font-family:var(--tech-mono); }
    #gameScreen #connDot { background:#62c073 !important; }
    #gameScreen #connDot.bg-rose-500 { background:#999999 !important; }
    #gameScreen #connPing { background:#62c073 !important; }
    #gameScreen #connPing.bg-rose-400 { background:#999999 !important; }
    #gameScreen #rangeBadge { border-radius:100px; background:#1f1f1f !important; border:0 !important; color:#999999 !important; font-family:var(--tech-mono); font-size:12px; }
    #gameScreen #rangeBadge span { color:#ededed !important; }
    #gameScreen #guessInput { background:#000 !important; border:1px solid var(--tech-line) !important; border-radius:0 !important; color:#ededed !important; font-family:var(--tech-mono) !important; outline:none; }
    #gameScreen #guessInput:focus { border-color:#52a8ff !important; box-shadow:0 0 0 1px #52a8ff !important; }
    #gameScreen #guessInput:disabled { color:#999999 !important; opacity:.65; }
    #gameScreen #hintBanner,#gameScreen #resultBanner,#gameScreen #errorBox { border:1px solid var(--tech-line) !important; border-radius:0 !important; background:#141414 !important; color:#ededed !important; }
    #gameScreen #hintBanner > div:first-child { color:#999999 !important; font-family:var(--tech-mono); font-size:12px; }
    #gameScreen #hintText,#gameScreen #resultTitle,#gameScreen #resultBody { color:#ededed !important; font-weight:500; }
    #gameScreen #hintBanner[data-state="correct"],#gameScreen #resultBanner[data-state="correct"] { border-left:3px solid #62c073 !important; }
    #gameScreen #hintBanner[data-state="close"] { border-left:3px solid #52a8ff !important; }
    #gameScreen #hintBanner[data-state="correct"] #hintText,#gameScreen #resultBanner[data-state="correct"] #resultTitle { color:#62c073 !important; }
    #gameScreen #hintBanner[data-state="close"] #hintText { color:#52a8ff !important; }
    #gameScreen #errorBox { color:#ededed !important; border-left:3px solid #999999 !important; font-family:var(--tech-mono); }
    #gameScreen #logEmpty { background:#000; border:1px dashed var(--tech-line); border-radius:0; }
    #gameScreen #log li { background:#000; border:1px solid var(--tech-line); border-radius:0 !important; font-family:var(--tech-mono); color:#ededed; gap:8px; }
    #gameScreen #log li span:first-child { background:transparent !important; color:#999999 !important; padding-left:0; }
    #gameScreen #log li span:nth-child(2) { color:#ededed; font-weight:500; }
    #gameScreen #log li span:last-child { display:inline-flex; align-items:center; gap:6px; background:#1f1f1f !important; border:0 !important; border-radius:100px !important; color:#999999 !important; font-size:11px; white-space:nowrap; }
    #gameScreen #log li span:last-child::before { content:""; width:6px; height:6px; border-radius:100px; background:#999999; }
    #gameScreen #log li span:last-child[data-state="correct"]::before { background:#62c073; }
    #gameScreen #log li span:last-child[data-state="close"]::before { background:#52a8ff; }
    #gameScreen #attemptBar span { border-radius:2px !important; background:#1f1f1f !important; }
    #gameScreen #attemptBar span.bg-zinc-900 { background:#52a8ff !important; }
    @media(max-width:650px) { #gameScreen header { align-items:stretch; } #gameScreen #modes { align-self:stretch; display:flex; } #gameScreen .mode-btn { flex:1; padding-left:7px; padding-right:7px; } .opening-card { padding:32px 23px; } #gameScreen #log li span:last-child { font-size:10px; } }

  </style>
</head>
<body class="bg-zinc-50 text-zinc-900 font-sans antialiased min-h-screen">
  <section id="mainMenu" class="opening-screen" aria-label="Main menu">
    <div class="float-field" aria-hidden="true"><span class="float-num" style="left:7%;top:11%;animation-delay:-0s;animation-duration:7s">7</span><span class="float-num" style="left:21%;top:22%;animation-delay:-1s;animation-duration:8s">24</span><span class="float-num" style="left:84%;top:14%;animation-delay:-2s;animation-duration:9s">50</span><span class="float-num" style="left:70%;top:19%;animation-delay:-3s;animation-duration:10s">12</span><span class="float-num" style="left:8%;top:73%;animation-delay:-4s;animation-duration:11s">42</span><span class="float-num" style="left:79%;top:76%;animation-delay:-5s;animation-duration:7s">99</span><span class="float-num" style="left:48%;top:7%;animation-delay:-6s;animation-duration:8s">3</span><span class="float-num" style="left:90%;top:51%;animation-delay:-0s;animation-duration:9s">18</span><span class="float-num" style="left:24%;top:91%;animation-delay:-1s;animation-duration:10s">5</span><span class="float-num" style="left:58%;top:88%;animation-delay:-2s;animation-duration:11s">64</span><span class="float-num" style="left:4%;top:43%;animation-delay:-3s;animation-duration:7s">100</span><span class="float-num" style="left:94%;top:4%;animation-delay:-4s;animation-duration:8s">19</span></div>
    <div class="opening-card">
      <div class="menu-kicker">Smart Java Game</div>
      <h1 class="menu-title">Number<br>Guessing<br>Game</h1>
      <p class="menu-sub">Think smart. Follow the clues.<br>Find the secret number.</p>
      <div class="menu-buttons">
        <button id="playMenu" type="button" class="menu-btn menu-primary">Play</button>
        <button id="exitMenu" type="button" class="menu-btn">Exit</button>
      </div>
      <p class="menu-foot">Easy · Medium · Hard</p>
    </div>
  </section>
  <section id="exitScreen" class="opening-screen" aria-label="Exit game" hidden>
    <div class="opening-card">
      <div class="menu-kicker">Number Guessing Game</div>
      <h2 class="menu-title">Thanks for playing!</h2>
      <p class="menu-sub">You may close this tab, or return to the main menu.</p>
      <button type="button" id="returnMenu" class="menu-btn menu-primary">Main Menu</button>
    </div>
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
    $('playMenu').focus();
  }
  $('playMenu').addEventListener('click', async () => {
    if (busy) return;
    $('mainMenu').hidden = true;
    $('exitScreen').hidden = true;
    $('gameScreen').hidden = false;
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
    $('returnMenu').focus();
  });
  $('returnMenu').addEventListener('click', showMenu);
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



# Smart Number Guessing Game

A small Java web app: the Java backend serves the browser UI and provides the game API. It uses only JDK modules and does not need Maven, Gradle, or third-party Java libraries.

## Requirements

- JDK 17 or newer. `run.bat` also detects a standard Eclipse Temurin installation if its `bin` folder is not yet on `PATH`.
- An internet connection for the page's Tailwind CSS and web fonts. The game itself runs locally.

## Run on Windows

Double-click `run.bat`, or open a terminal in this folder and run:

```bat
run.bat
```

Open [http://localhost:8080](http://localhost:8080) in your browser. Keep the terminal open while playing; press Ctrl+C to stop the server. To use a different port, run `run.bat 8081` and open `http://localhost:8081`.

The local launcher listens only on `127.0.0.1`; it is not exposed to other computers on your network.

## Deploy the complete Java app to Render

The project includes a `Dockerfile` and `render.yaml` for Render's Docker-based Java hosting. Vercel does not provide a standard Java serverless runtime, so it cannot directly run this Java backend.

1. Push this project folder to a GitHub repository.
2. In Render, choose **New → Blueprint**, select that repository, and apply the `render.yaml` blueprint.
3. Open the Render service URL once the deployment is healthy.

The web server reads Render's `PORT` environment variable and uses `APP_HOST` for its bind address. It defaults to `127.0.0.1` for local runs; the Render configuration sets `APP_HOST` to `0.0.0.0` for the container. Game statistics are in memory and reset when the service restarts or sleeps.

## Game modes

| Mode | Range | Attempts | Clues | Score multiplier |
|---|---:|---:|---|---:|
| Easy | 1–50 | 10 | Same clue rules | 1× |
| Medium | 1–100 | 7 | Same clue rules | 2× |
| Hard | 1–500 | 8 | Same clue rules | 4× |

All modes say **“You're close!”** when the guess is one away in either direction, and **“Correct!”** when it matches. Other guesses say **“Too low”**, **“Too high”**, **“Way too low”**, or **“Way too high.”** A miss counts as “way too far” at 10 numbers in Easy, 20 in Medium, or 100 in Hard.

Each new page load starts a fresh, private game. Changing difficulty or selecting **Play again** within the same page keeps that player's session stats. Refreshing the page or restarting the server resets them.

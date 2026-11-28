# Game Night TV

Turn a Fire TV (or any Android TV) into a party-game console. The games run on a home server
in Docker, and everyone plays from their phone by scanning a QR code on the TV. Nobody installs
an app or creates an account.

```
 phones ──scan QR──▶  https://<server-ip-dashed>.local-ip.sh:<port>  ◀── "Game Night" TV app
                                │
                     Caddy (HTTPS, auto-refreshed cert)
                                │
     ┌──────────────┬───────────┼────────────┬────────────┬───────────┐
 Open Party Lab  Play With TV  HexStacker   irori   Pizza Peers   Codenames
```

Sister project: [Cinema Home](https://github.com/RonakToprani/cinema-home), an ad-free native home screen for
the same Fire TV (photo of the day, clock, weather, markets, radio) that launches Aero from its first tile.
Kept as a separate repo on purpose.

## What's in here

| Path | What it is |
|---|---|
| `server/docker-compose.yml` | Every game plus a Caddy HTTPS front door, each with `restart: unless-stopped` |
| `server/docker/` | Dockerfiles for games that don't ship their own |
| `server/caddy/` | Caddy config and an entrypoint that keeps the TLS certificate fresh |
| `server/hub/` | The TV menu: big tiles you move between with the remote, plus live ready/offline badges. Edit `games.json` to add games. |
| `tv-app/` | A small Android TV / Fire TV app (a full-screen WebView) that opens the menu. It builds in Docker. |

## Games

| Port | Game | Type | Players | Upstream |
|---|---|---|---|---|
| 8109 | Pocket Sports | Wii-Sports style: tennis, bowling, golf, baseball, swordplay, tanks, ping pong… (phone = motion controller) | 1–4 | [qwendor/pocketsports](https://github.com/qwendor/pocketsports) |
| 8110 | Swing Sports | Swing to play bowling, golf, home-run derby, tennis doubles | 1–6 | [SST47/swing-sports](https://github.com/SST47/swing-sports) |
| 8111 | Tennis Training | First-person tennis, your phone is the racket | 1 | [doncebay/tennis-training](https://github.com/doncebay/tennis-training) |
| 8101 | Open Party Lab | ~20 minigames: artillery, gallery shooter, drift racing, arena survival, light cycles… | 2–8 | [Hartwich/Open-Party-Lab](https://github.com/Hartwich/Open-Party-Lab) |
| 8102 | Play With TV | ~20 games with the phone as a motion controller: fighting, racing, rhythm, co-op | 1–8 | [leadupofficial/playwithtv](https://github.com/leadupofficial/playwithtv) |
| 8105 | HexStacker Party | Falling-block battle royale | 1–8 | [tim4724/HexStacker-Party](https://github.com/tim4724/HexStacker-Party) |
| 8114 | Matah | Quiplash-style quips, speed trivia, Fibbage-style bluffing | 3–8 | [IACBI/matah](https://github.com/IACBI/matah) |
| 8115 | Rumpus | Quiplash, Trivia Blast and Fibbage clones | 3–8 | [bearni95/rumpus](https://github.com/bearni95/rumpus) |
| 8116 | Razzia | Kahoot-style quiz host, write your own quizzes | 1–20 | [Ralex91/Razzia](https://github.com/Ralex91/Razzia) |
| 8106 | irori | Blade duel, bowling, quiz, card games | 1–8 | [haranishi/irori](https://github.com/haranishi/irori) |
| 8107 | Pizza Peers | Chaotic co-op pizza kitchen | 2–8 | [Pandaqi/pizza-peers](https://github.com/Pandaqi/pizza-peers) |
| 8108 | Codenames | Team word-spy game | 4–10 | [jbowens/codenames](https://github.com/jbowens/codenames) |

All credit for the games goes to their authors. This repo only packages them, and each keeps
its own license.

Tried and dropped: two 3D kart racers (racafe/kart-multiplayer, zulfdzli/LakefrontKart). Great on a
laptop, but a Fire TV's Mali-G31 GPU manages about 5 fps even with every effect off. Razzia runs from
its published image (`ralex91/razzia`), so it isn't in the clone list.

## Making 3D games playable on a cheap TV

A Fire TV / Android TV WebView reports `devicePixelRatio` 2, so WebGL games render at full 1080p on
a GPU built for menus. The TV app injects a script before every page loads that:

- caps `devicePixelRatio` (default 1.0, which on a 1080p TV means games render at 960×540 and the TV
  upscales; 1280×720 was 2.5× slower on this GPU. Tune it without rebuilding:
  `adb shell am start -n com.gamenight.tv/.MainActivity --ef dpr 0.75`),
- disables `backdrop-filter` blur everywhere (a large GPU cost, purely cosmetic),
- exposes `window.GAMENIGHT_TV = { lowPower: true }`.

The TV app also appends `GameNightTV` to its user agent, and the Dockerfiles for the 3D games
(`server/docker/*.Dockerfile`) patch shadows and MSAA off when that string is present. Laptops keep
the full look. Measured on a 2023 TCL S4: Tennis Training went from 5 fps to ~30 fps.

Remote debugging is enabled in the app: `adb forward tcp:9223 localabstract:webview_devtools_remote_<pid>`
then open `http://localhost:9223/json` for Chrome DevTools against the TV.

## Why HTTPS, and the local-ip.sh trick

Phones only grant motion sensors (tilt or swing to play) to secure pages, and iOS is strict
about secure WebSockets. Installing a homemade certificate authority on every guest's phone
isn't practical, so this setup uses [local-ip.sh](https://local-ip.sh). `10-0-0-79.local-ip.sh`
resolves to `10.0.0.79`, and local-ip.sh publishes a real Let's Encrypt wildcard certificate for
`*.local-ip.sh`. Caddy downloads it at startup and re-checks it every 12 hours.

> The private key for that certificate is public by design. That's fine for LAN party games,
> but don't put anything sensitive behind it.

Your router must allow DNS answers that point to private IPs. Most do; check with
`dig 10-0-0-79.local-ip.sh`.

## Setup

**Server** (any Docker host; tested on an Intel Mac running Docker Desktop):

```sh
git clone https://github.com/RonakToprani/tv.git && cd tv/server
./clone-games.sh                 # shallow-clones every game into server/src/
cp .env.example .env             # then edit: your server IP (dashed) and two random secrets
docker compose up -d --build     # first build takes a while on an old machine
```

Give the server a DHCP reservation in your router so its IP (and therefore the hostname) never changes.

**TV app:**

0. Create a signing key once (git-ignored; without it every build is signed with a random debug key
   and the TV refuses updates):
   ```sh
   cd tv-app && mkdir -p keystore && keytool -genkeypair -keystore keystore/gamenight.jks -alias gamenight \
     -keyalg RSA -keysize 2048 -validity 10000 -storepass gamenight -keypass gamenight -dname "CN=Game Night TV"
   ```
1. On the Fire TV, unlock developer mode: Settings → My Fire TV → About, then press the TV name 7 times.
   Then turn on Developer Options → ADB debugging.
2. Build and install:
   ```sh
   cd tv-app
   docker build --build-arg HUB_URL=https://10-0-0-79.local-ip.sh:8088/ -o out .
   adb connect <tv-ip>:5555 && adb install -r out/GameNight.apk
   ```
3. "Game Night" now appears in your apps. On the remote, Back returns to the menu and Menu (☰)
   changes the server address.

## Adding a game

1. Add a service to `server/docker-compose.yml`.
2. Add an `https://:81xx` block, plus a `/up/81xx` health probe, to `server/caddy/Caddyfile`.
3. Add a tile to `server/hub/games.json`.
4. Run `docker compose up -d --build`. The TV picks up the new tile automatically, with no reinstall.

## License

The packaging in this repo (compose files, Dockerfiles, hub, TV app) is MIT-licensed. The games are
the property of their respective authors under their own licenses.

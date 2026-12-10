# Adaptive Payment Friction

A college demo prototype that adapts how much friction (checks, confirmations, warnings) a payment gets, based on its risk.

## Structure

| Folder | Purpose |
|---|---|
| `app/` | Demo application |
| `dataset/` | Datasets (keep large or sensitive data out of git) |
| `parser/` | Payment and transaction parsing |
| `friction-policy/` | Logic that decides how much friction to apply |
| `docs/` | Documentation |

## Status

Early prototype.

## Run the desktop prototype

```
mvn install                         # build + run tests (needs Java 17, Maven)
cd app && mvn javafx:run            # demo app (see the "Demo scenarios" tab)
cd friction-policy && mvn exec:java # simulation -> dataset/*.csv, docs/simulation_chart.png
```

## Web version (opens on a phone)

```
mvn install -DskipTests
cd web && mvn spring-boot:run
```

Open `http://localhost:8080` on the laptop, or the `http://<laptop-ip>:8080` address printed in the console on a phone connected to the same Wi-Fi. Spring Boot (Java) serves the REST API and the mobile page; the parser and friction-policy modules are shared with the JavaFX app.

## Live demo for an audience

```
brew install cloudflared qrencode   # once
./demo-live.sh                      # starts the app + a public link + QR code (saved as demo-qr.png)
```

Each visitor gets their own session data. On a phone, use "Add to Home Screen" to install it like an app.

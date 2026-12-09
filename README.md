# Adaptive Payment Friction

Prototype for a college demo: a system that adapts the amount of friction (checks, confirmations, warnings) shown during a payment based on risk.

## Structure

| Folder | Purpose |
|---|---|
| `app/` | Demo application |
| `dataset/` | Datasets (keep large/sensitive data out of git) |
| `parser/` | Payment/transaction parsing |
| `friction-policy/` | Logic that decides how much friction to apply |
| `docs/` | Documentation |

## Status

Early prototype. Repository is private for now.

## Run the college prototype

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

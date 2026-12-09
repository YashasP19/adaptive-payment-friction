# Adaptive Payment Friction

Prototype for a college demo: a system that adapts the amount of friction (checks, confirmations, warnings) shown during a payment based on risk.

## Structure

| Folder | Purpose |
|---|---|
| `app/` | Demo application |
| `dataset/` | Datasets (keep large/sensitive data out of git) |
| `parser/` | Payment/transaction parsing |
| `friction-policy/` | Logic that decides how much friction to apply |
| `federated/` | Federated learning components |
| `study/` | User study materials |
| `paper/` | Write-up |
| `docs/` | Documentation |

## Status

Early prototype. Repository is private for now.

## Run the college prototype

```
mvn install                         # build + run tests (needs Java 17, Maven)
cd app && mvn javafx:run            # demo app (see the "Demo scenarios" tab)
cd friction-policy && mvn exec:java # simulation -> dataset/*.csv, docs/simulation_chart.png
```

# OrbitalStrike (Paper 1.20.1)

Server-side Paper plugin. Homing orbital laser bombardment with real terrain destruction.

## Build
Requires JDK 17 + Maven:
    mvn package
Jar: target/OrbitalStrike-1.0.0.jar  -> put it in your server's /plugins folder and restart.
No JDK? Push this folder to a GitHub repo; the included workflow (.github/workflows/build.yml)
builds the jar - download it from the Actions run's "Artifacts".

## Commands (permission orbitalstrike.use, default op; console always allowed)
/orbitalstrike <player> [seconds]        same as start
/orbitalstrike start <player> [seconds]
/orbitalstrike once <player>             one single homing strike
/orbitalstrike stop [player]
/orbitalstrike status
/orbitalstrike reload

## ServerTap test
curl -X POST -H "key: YOUR_SERVERTAP_KEY" -d "command=orbitalstrike start YourName" http://SERVER:4567/v1/server/exec

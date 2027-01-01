# Crucible Earnings

Personal Android home-screen widget showing Steven's AdMob ad earnings across all Crucible games.

## Backend (`server/`)

- Fly app `crucible-earnings`: https://crucible-earnings.fly.dev
- `GET /healthz` is open. `GET /api/earnings` requires the header `X-Api-Key` (or `Authorization: Bearer <key>`). Add `?refresh=1` to bypass the 10-minute cache.
- Uses the AdMob API `networkReport:generate` for `accounts/pub-9080659165255670`, dates in America/Detroit, USD.
- Returns totals (earnings, impressions, clicks, eCPM) for today, yesterday, last 7 days, this month and last month; per-app breakdowns for today, yesterday and this month; and a daily series for the last 7 days.
- Secrets live only in Fly secrets: `ADMOB_CLIENT_ID`, `ADMOB_CLIENT_SECRET`, `ADMOB_REFRESH_TOKEN`, `EARNINGS_API_KEY`. None are in this repo.
- Deployed without a Docker build (Fly's remote builders were timing out): the machine runs the stock `python:3.13-slim` image with `server.py` attached as a machine file.
  To redeploy code changes:
  `flyctl machine update <machine-id> --app crucible-earnings --file-local /app/server.py=server/server.py --yes`
  To rotate the API key or token: `flyctl secrets import --app crucible-earnings < file` (never echo the file).
- One shared-cpu-1x 256 MB machine, auto-stop when idle, auto-start on request.

## Android app (`android/`)

Package `com.crucibleworks.earnings`. Resizable widget:

- Small (under ~240dp wide or ~100dp tall): Today and This month.
- Medium (4x2): Today, Yesterday, 7 days, Month, plus the top 3 games this month and a refresh button.
- Large (4x3 and up): Today, This month, Yesterday, Last 7 days, Last month, plus up to 6 games this month and a refresh button.

Tapping the widget opens the app screen with all totals, per-game breakdowns (today, yesterday, this month) and a 7-day daily chart. WorkManager refreshes about every 30 minutes.

The backend URL and API key are baked into BuildConfig at build time. The key is read from `/workspace/admob_widget/api_key`, which is outside the repo. The release is signed with the Crucible Works upload keystore (`/workspace/play_keys/keystore.properties`), the same key as Car Link.

Build:

    cd android
    export JAVA_HOME=/home/box/android/jdk ANDROID_HOME=/home/box/android ANDROID_SDK_ROOT=/home/box/android
    ~/.gradle/wrapper/dists/gradle-8.14.3-all/*/gradle-8.14.3/bin/gradle --no-daemon assembleRelease testDebugUnitTest

`screenshots/` holds Robolectric-rendered previews, not captures from a phone.

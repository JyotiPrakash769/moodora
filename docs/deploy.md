# Deploying MOODORA

The first release costs nothing to run (spec §15):

```
Phone app ─┐                                  ┌─ Cloudflare Pages: the website (static files)
Browser ───┴─ https ─► Cloudflare edge ───────┤
                                              └─ Cloudflare Tunnel ─► this laptop:
                                                   cloudflared ─► Caddy (/api only) ─► Spring Boot
                                                                                         ├─ PostgreSQL + pgvector
                                                                                         └─ VibeAI ─► Ollama (GPU)
```

The tunnel is an outbound connection from the laptop, so no router port is opened and the database, VibeAI and
Ollama are never reachable from the internet. **When the laptop is off, the website still loads but search,
accounts and Mood AI stop working.** That is expected at this stage.

You need a free Cloudflare account and a domain added to it (for the API's address, e.g. `api.example.com`). Free
`trycloudflare.com` addresses change on every restart, which would break the Android app.

Below, `api.example.com` stands for your API address and `moodora.pages.dev` for your website's.

## 1. The backend and the tunnel

1. In the Cloudflare dashboard, go to **Zero Trust → Networks → Tunnels → Create a tunnel**, choose
   **Cloudflared**, and name it `moodora`. On the "Install connector" step, copy the token (the long value after
   `--token`). You don't need to install anything; Docker runs the connector.
2. On the tunnel's **Public Hostname** tab, add `api.example.com` with service **HTTP** and URL `caddy:80`.
3. In the repository folder, copy `.env.example` to `.env` and fill it in:
   - `MOODORA_DB_PASSWORD`: a long random value. **Set it before the database is first created**; changing it
     later needs `ALTER USER moodora PASSWORD '…'` inside PostgreSQL as well.
   - `MOODORA_CORS_ORIGINS`: your website's address, e.g. `https://moodora.pages.dev`.
   - `CLOUDFLARE_TUNNEL_TOKEN`: the token from step 1.
   - `MOODORA_CONTACT`: a project URL or contact page (Wikimedia asks importers for one).
   - Keep `SPRING_PROFILES_ACTIVE=prod`. With it, the backend refuses to start if the password is the default,
     an origin is not `https://`, or rate limits are off.
4. Make sure Ollama is running with the models pulled (`ollama pull qwen3:4b`, `ollama pull paraphrase-multilingual`).
5. Start everything:

   ```powershell
   docker compose --profile public up -d --build
   ```

6. Check it: `https://api.example.com/actuator/health` should answer `{"status":"UP"}`, and
   `https://api.example.com/api/v1/meta` the API's details.

### Without a domain: a quick tunnel

To try MOODORA live before you have a domain, leave `CLOUDFLARE_TUNNEL_TOKEN` empty and start:

```powershell
docker compose --profile full --profile quick up -d --build
docker logs moodora-cloudflared-quick-1 2>&1 | Select-String trycloudflare.com
```

The log shows the API's address, `https://<random-words>.trycloudflare.com`. It needs no Cloudflare account, but
**it changes whenever the `cloudflared-quick` container restarts** (including a reboot). Each time, set the new
address as `VITE_API_BASE` in Pages and redeploy the website. Android releases built with `-PmoodoraConfig` (below)
pick up the new address from the website on their own.

`restart: unless-stopped` brings the stack back after a reboot once Docker Desktop starts. In Docker Desktop's
settings, turn on **Start Docker Desktop when you sign in**.

### The catalogue

A fresh database has only the seed titles. Import the catalogue as in [data-sources.md](data-sources.md), then
embed it and write AI profiles (see the README). Run imports from the command line; nothing on the public API can
start one.

### Backups

```powershell
docker compose exec db pg_dump -U moodora -Fc moodora > moodora-$(Get-Date -Format yyyyMMdd).dump
```

Keep the backups off the laptop: they hold accounts and watchlists.

## 2. The website (Cloudflare Pages)

Easiest is Pages' Git integration, which rebuilds on every push:

1. **Workers & Pages → Create → Pages → Connect to Git**, and pick the MOODORA repository.
2. Build settings:
   - Framework preset: **None**
   - Root directory: `web`
   - Build command: `npm ci && npm run build`
   - Build output directory: `dist`
   - Environment variable: `VITE_API_BASE` = `https://api.example.com` (no trailing slash)
3. Deploy. The site is served at `https://<project>.pages.dev`; add a custom domain under **Custom domains** if you
   like, and list every address the site is served from in `MOODORA_CORS_ORIGINS`.

The build writes `_headers` (a content security policy that allows API calls only to `VITE_API_BASE`, plus HSTS and
long caching for hashed assets) and `_redirects` (so deep links reach the app). A production build with an
`http://` API address fails on purpose.

Alternatively, deploy from this machine without Git: `cd web; $env:VITE_API_BASE="https://api.example.com"; npm run build; npx wrangler pages deploy dist --project-name moodora`.

## 3. The Android app

Release builds are minified with R8, signed with your own key, and refuse a plain-http API address.

1. Create a signing key once, and keep it and its password safe and **out of the repository**. Losing it means
   you can never update the app on devices that installed it:

   ```powershell
   keytool -genkeypair -keystore $HOME\moodora-release.jks -alias moodora -keyalg RSA -keysize 3072 -validity 10000
   ```

2. Create `android/keystore.properties` (ignored by Git):

   ```properties
   storeFile=C:/Users/you/moodora-release.jks
   storePassword=…
   keyAlias=moodora
   keyPassword=…
   ```

3. Build with your API address:

   ```powershell
   cd android; ./gradlew assembleRelease -PmoodoraApi=https://api.example.com/
   ```

   To let installed apps follow the API when it moves, also pass the website's config file. The website build
   writes `app-config.json` from `VITE_API_BASE`; the app reads it at startup, remembers it, and reads it again
   when the API stops answering. `-PmoodoraApi` is then only the address used until the first lookup:

   ```powershell
   ./gradlew assembleRelease -PmoodoraApi=https://api.example.com/ -PmoodoraConfig=https://moodora.pages.dev/app-config.json
   ```

   The APK is `android/app/build/outputs/apk/release/app-release.apk`. Use `bundleRelease` instead for an
   `.aab` if you publish to Google Play.

4. Raise `versionCode` (and `versionName`) in `android/app/build.gradle.kts` for every release; Android won't
   install an update with the same or a lower code.

To test a release build on the emulator against the laptop, build without `-PmoodoraApi` (it defaults to
`http://10.0.2.2:8080/`, the only plain-http address allowed).

## 4. Before announcing a release

- [ ] `.env` has a real database password and the tunnel token; `git status` shows neither `.env` nor
      `keystore.properties`.
- [ ] `https://api.example.com/actuator/health` is UP, and `https://api.example.com/` shows only "MOODORA API".
- [ ] The website loads, search works, and a Mood AI request returns picks.
- [ ] The Android release build is installed on a real phone and reaches the API over https.
- [ ] Licences re-checked if any model, data source or dependency changed ([licences.md](licences.md)).
- [ ] Tag the release: `git tag -a vX.Y.Z -m "MOODORA X.Y.Z"` and push the tag.

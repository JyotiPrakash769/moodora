# Licence review

Reviewed on 2026-12-07 for the first public release (spec §14 and Phase 7). Repeat it whenever a model, data
source or dependency is added or upgraded. This is a record of what the licences say, not legal advice.

## MOODORA itself

| Part | Licence |
|---|---|
| Application code (backend, AI service, website, Android app) | AGPL-3.0 ([LICENSE](../LICENSE)) |
| Documentation, including the emotional taxonomy | CC BY 4.0 |
| Seed titles and their emotional profiles | CC BY 4.0 |

AGPL-3.0 means anyone who runs a modified MOODORA as a public service must offer its source to that service's users.

## AI models

Model weights have their own licences, separate from the software that runs them.

| Model | Used for | Licence | Notes |
|---|---|---|---|
| Qwen3 4B (`qwen3:4b` in Ollama) | Mood interpretation, emotional profiles, explanations | Apache-2.0 | Replaced Qwen2.5 3B in Phase 7. |
| paraphrase-multilingual-mpnet-base-v2 (`paraphrase-multilingual`) | Embeddings for semantic matching | Apache-2.0 | |
| Whisper `base` (ggml build from whisper.cpp) | Speech to text | MIT | Runs inside the VibeAI container. |
| Device text-to-speech voices | Reading picks aloud | The device's own | Nothing is bundled; Android and browser voices are used as installed. |

**Qwen2.5 3B is not suitable.** Its licence (Qwen Research License Agreement) grants use "for non-commercial
purposes only", defined as research or evaluation. A public service falls outside that, so Phase 7 moved to
Qwen3 4B. Keep this in mind before switching models: Qwen2.5 0.5B, 1.5B, 7B, 14B and 32B are Apache-2.0, but 3B and
72B are not.

## Data

Details, attribution and import rules are in [data-sources.md](data-sources.md). Terms were re-read on 2026-12-07
and had not changed:

| Source | Licence | What it requires |
|---|---|---|
| Wikidata | CC0 1.0 | Nothing; credited as a courtesy. Automated clients must send a descriptive User-Agent with contact details (`MOODORA_CONTACT`). |
| TVmaze | CC BY-SA 4.0 | Credit and a link back (title pages link to each show). Any redistributed export of TVmaze-derived fields stays CC BY-SA. Posters may be hotlinked and cached; their copyright is not stated, so they are credited "Poster via TVmaze" and can be switched off per provider. |

## Fonts

| Font | Licence | Where |
|---|---|---|
| Manrope, Fraunces | SIL OFL 1.1 | Web: the `@fontsource-variable` packages carry the licence. Android: [android/FONTS-OFL.txt](../android/FONTS-OFL.txt). |

## Software dependencies

All are compatible with AGPL-3.0: permissive licences (Apache-2.0, MIT, BSD, ISC, PSF) can be combined with it,
and the weak-copyleft ones (MPL-2.0, EPL-2.0, LGPL) are used as unmodified libraries.

| Component | Licences found |
|---|---|
| Backend (Spring Boot, Jackson, Flyway, PostgreSQL JDBC, Hibernate Validator) | Apache-2.0 (most), MIT (SLF4J, Checker Framework), BSD-2-Clause (HdrHistogram, PostgreSQL JDBC), EPL-1.0 / LGPL-2.1 dual (Logback), EPL-2.0 / GPL-2.0 with Classpath Exception (Jakarta Annotations) |
| AI service (FastAPI, Uvicorn, httpx, Pydantic, pywhispercpp) | MIT, BSD-3-Clause, Apache-2.0, PSF-2.0, MPL-2.0 (certifi, tqdm) |
| Website (React, React Router, TanStack Query, Motion) | MIT; fonts OFL-1.1 |
| Android (AndroidX, Compose, Kotlin, kotlinx, Retrofit, OkHttp, Coil) | Apache-2.0; BSD-3-Clause (protobuf inside DataStore) |
| Containers | PostgreSQL and pgvector: PostgreSQL Licence. Caddy, cloudflared: Apache-2.0. Python image: PSF and Debian packages. Eclipse Temurin: GPL-2.0 with Classpath Exception. |
| Runtime tools | Ollama: MIT. |

How the lists were made: website and AI service from each installed package's own metadata; backend and Android
from each resolved artifact's Maven POM (Android artifacts without a licence in their POM are AndroidX, Kotlin,
kotlinx and OkHttp modules, all published under Apache-2.0).

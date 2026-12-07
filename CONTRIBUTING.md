# Contributing to MOODORA

Thank you for helping. MOODORA recommends films and series by how people feel, so it handles emotional disclosures;
please read the [principles](README.md#principles) before you start.

## Ways to help

- **Report a bug or suggest a feature** with the issue forms. Search first: someone may have reported it already.
- **Improve the catalogue or the emotional taxonomy.** Disagree with how a title "feels"? Open an issue with the
  title and what you'd change. Profiles are interpretations, and better ones are welcome.
- **Translate or review wording**, especially for languages the team doesn't speak.
- **Write code**: issues labelled `good first issue` are a good start.

Security problems go through [SECURITY.md](SECURITY.md), not public issues.

## Setting up

Follow [Run it locally](README.md#run-it-locally). You need JDK 25, Node 22+, Docker Desktop and, for the app, the
Android SDK. Ollama is optional: without it VibeAI falls back to rule-based reading.

## Making a change

1. For anything bigger than a small fix, open an issue first so we can agree on the approach.
2. Fork, then branch from `main`.
3. Keep the change focused, and match the style of the code around it.
4. Run the checks for the parts you touched:

   | Part | Check |
   |---|---|
   | Backend | `cd backend; ./gradlew test` (needs Docker for PostgreSQL) |
   | AI service | `cd ai-service; python -m pytest` |
   | Website | `cd web; npm run lint; npm run build` |
   | Android | `cd android; ./gradlew assembleDebug` |

5. Update the docs when behaviour or the API changes (`docs/api.md`, the README).
6. Open a pull request and fill in the template. CI runs the same checks.

## Rules that keep MOODORA trustworthy

- **Never claim to diagnose** anyone's emotions or mental health, in code, prompts or copy.
- **Privacy first.** Don't store raw mood text or voice unless the person opted in. Don't send personal data to
  third-party services.
- **No spoilers** in explanations or summaries.
- **Licences before code.** Any new data source, model or dependency needs a licence compatible with AGPL-3.0 (see
  [docs/licences.md](docs/licences.md)). Model weights have their own licences; check them separately. No
  scraping and no pirated sources.
- **Accessibility and reduced motion** are part of done, not extras.
- **No secrets in commits.** `.env`, keystores and `keystore.properties` are ignored; keep it that way.

## Licence of contributions

By contributing you agree that your code is licensed under [AGPL-3.0](LICENSE), and documentation and taxonomy
changes under CC BY 4.0, the same as the rest of the project.

Everyone taking part agrees to the [Code of Conduct](CODE_OF_CONDUCT.md).

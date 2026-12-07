# Security policy

MOODORA stores accounts, watchlists and, when people opt in, their mood history. Please help keep it safe.

## Reporting a vulnerability

**Don't open a public issue.** Use GitHub's private reporting instead: on the repository's **Security** tab, choose
**Report a vulnerability**. Only the maintainers can see the report.

Please include what is affected, how to reproduce it, and what an attacker could do. We aim to acknowledge reports
within a week and to fix serious problems before discussing them publicly. Tell us if you'd like credit.

## In scope

- The backend API, authentication and rate limits
- The AI service, including prompt injection that leaks data or bypasses the spoiler and health-language checks
- The website and the Android app
- The deployment setup in `docker-compose.yml` and `deploy/`

## Out of scope

- Denial of service by sheer volume against the single-laptop deployment
- Vulnerabilities in third-party services (report those to the provider)
- Missing security headers with no demonstrable impact

## Supported versions

Only the latest release and `main` receive fixes.

# DOOSHAT Security

## Reporting
Please do not publish passwords, signing keys, service-account files, access tokens, or private credentials in issues or discussions. Contact the repository owner privately to report a security concern.

## Repository visibility
This repository is public. Source code and every committed file, including Git history, can be viewed and copied by anyone. Deleting a secret from the latest version does not remove it from earlier commits.

## Keep private material out of Git
- Android signing keystores and their passwords must stay outside the repository.
- Keep service-account JSON files, OAuth client secrets, private keys, access tokens, and .env files out of Git.
- Store build credentials in GitHub Actions Secrets and reference them through the secrets context.
- The Firebase Android configuration file and Firebase client API key are client-side configuration, not server credentials. Restrict API key usage where supported and secure Firebase with Authentication, App Check where appropriate, and strict Firestore/Storage Security Rules.
- Never put FCM server credentials or service-account private keys in Android code or public source files.

## If a secret is exposed
Revoke or rotate it at its issuing provider immediately. Removing it from the current branch is not sufficient because Git history and forks may retain copies.

# Security

## Reporting

Do not publish passwords, signing keys, service-account files, access tokens, or private credentials in issues or discussions. Report security concerns through a private channel.

## Repository visibility

Source code and committed files, including Git history, may be viewed and copied by anyone when repository visibility is public. Removing a value from the latest revision does not remove it from earlier commits.

## Private material

- Keep signing keystores, passwords, private keys, service-account files, access tokens, and environment files out of source control.
- Store build credentials in protected repository secrets.
- Treat client-side configuration as public; enforce access through authentication, authorization policies, and provider-side restrictions.
- Never include server credentials in client code.

## Exposure response

Revoke or rotate exposed credentials with the issuing provider. Removing them from the current branch is not sufficient because history and copies may retain them.
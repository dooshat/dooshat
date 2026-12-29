# Automation Script

This directory contains source and manifest settings for an external automation project.

## Setup

1. Create a standalone project in the script provider.
2. Copy the source file and manifest from this directory.
3. Configure required provider credentials in the provider's protected settings; do not commit secrets.
4. Grant only the scopes and roles required by the configured operations.
5. Deploy using the provider's managed deployment process and restrict access according to the authentication checks in the source.

## Maintenance

A repository commit does not automatically update an independently deployed script. Publish a new version through the provider after reviewing changes.

Do not expose deployment URLs, access tokens, private keys, or service credentials in browser code or public discussions.
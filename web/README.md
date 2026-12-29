# Browser Module

This directory contains browser-side source, static resources, and local preview support.

## Local preview

Run `node serve.mjs` from this directory and open the local address printed by the server. Some integrations require an authorized origin and an active network connection.

## Validation

Local syntax checks do not verify external service behavior. Validate authentication, data operations, media handling, and platform-specific behavior in a controlled test environment before release.
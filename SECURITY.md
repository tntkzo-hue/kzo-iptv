# Security policy

## Reporting a vulnerability

Please report security problems **privately** with GitHub's *Report a vulnerability* button (Security tab of this repository)
rather than in a public issue. You will get an answer as soon as possible; this is a small personal project, so there is no guaranteed delay.

## What to know

- The account (server address, username, password) is stored **in clear text** in `config.json` in the app's external files folder.
  This is documented in the [README](README.md#privacy). Anyone with physical or USB access to the unlocked device can read it.
- The parental code is hashed (SHA-256, salted with a constant string) and only guards the Preferences screen. It is a convenience, not a security boundary.
- Traffic to the provider uses whatever scheme you configure; many providers only offer plain `http`. The app allows cleartext traffic for that reason.
- The release you build is signed with a **debug key** generated on your machine. Do not publish or share that key.

## Scope

Reports about a provider's service, a stream's content or an account you do not own are out of scope.

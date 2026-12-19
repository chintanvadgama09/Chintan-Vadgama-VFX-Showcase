# Turning on Google sign-in (one time, free)

Google only lets an app open its sign-in screen once the app is registered to a developer.
There are no keys to copy into the app: Google recognises it by its package name and signing certificate.

1. Open https://console.cloud.google.com and create a project, e.g. "Simple Stickies".
2. **Turn on the Drive API:** https://console.cloud.google.com/apis/library/drive.googleapis.com -> **Enable**.
3. **Set up the consent screen:** https://console.cloud.google.com/auth/overview -> **Get started**.
   App name `Simple Stickies`, your email as support and contact email, audience **External**.
   Then open https://console.cloud.google.com/auth/branding and fill in (required before publishing):
   - Home page: `https://chintanart.in/simplestickies/`
   - Privacy policy: `https://chintanart.in/simplestickies/privacy.html`
   - Authorized domain: `chintanart.in`
4. **Register the app:** https://console.cloud.google.com/auth/clients -> **Create client** -> type **Android**.
   - Package name: `cvapps.simplestickies`
   - SHA-1: `F3:F3:C2:06:C1:0D:24:25:FF:3E:39:F5:47:89:22:9A:31:E4:07:D4`
5. **Add the permission:** https://console.cloud.google.com/auth/scopes -> **Add or remove scopes** ->
   `https://www.googleapis.com/auth/drive.appdata` (listed as non-sensitive) -> **Save**.
6. **Let everyone sign in:** https://console.cloud.google.com/auth/audience -> **Publish app**.
   While it stays in "Testing", only the test users you list there can sign in.

Then open the app -> Settings -> Backup & sync -> **Sign in**. New settings can take a few minutes to work.

If the app is ever sold or shared through Google Play with Play App Signing, Google signs it with its own
certificate. Create a second Android client with the SHA-1 shown in Play Console under App signing.

## How sync works

- Notes are kept in one file in a hidden app folder in the user's own Drive. The app can't see any other Drive files.
- Syncs when the app opens, a few seconds after an edit, and about every 3 hours in the background.
- The newest edit of a note wins. If two phones changed the same text while offline, the older one is kept as
  "(other version)".
- Signed out, the app never uses the network.

## Testing sync without Google

Run `python tools/mock_drive.py`, then run the debug build in the emulator. It installs next to the real app.

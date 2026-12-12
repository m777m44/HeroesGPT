# Google Workspace integration

The dashboard is in Settings → Google Workspace. Connect Drive, Gmail and Calendar
individually using Google Play services and approve the requested scopes. Each service may
use a different account; check the displayed account before using it. This is Google API
authorization, not Credential Manager sign-in. It requires Play services, enabled APIs,
a Google Cloud Android OAuth client registered to `com.heroes.gpt` and the signing
certificate, and any consent-screen verification Google requires (especially Gmail).

Drive's `drive.file` scope only sees files created by or explicitly opened with the app;
it is not access to every file. The dashboard reads up to 10 files, five inbox *headers*,
and five future calendar events. A selected message ID can be read as plain text; HTML
and attachments are not included. Calendar access is read-only: it cannot create reminders
or events. Creating a Drive text file creates a **new** file, does not update an existing
one, and requires confirmation. A timeout can mean the upload succeeded; inspect Drive
before retrying. GET calls retry a bounded number of times for transient failures; writes
are never automatically replayed. A retry cannot guarantee network availability.

Google tokens use EncryptedSharedPreferences backed by Android Keystore, not pickle.
Existing Google credentials are migrated from the older Keystore-encrypted settings store
only after the encrypted-preference write succeeds. The new preferences are excluded from
Android backups because the encryption key does not survive a restore.
Disconnect removes local credentials; it does not revoke Google consent. Account data is
shown on demand and is not stored by this dashboard; agents can receive the requested data
as untrusted tool results. Do not include confidential data in prompts without consent.
Live account/consent and quota behavior require real-device and Google Cloud verification.

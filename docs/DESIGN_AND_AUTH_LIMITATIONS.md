# Design references, providers and account linking

## What is included

HEROES AGENTS can browse the existing Titan index (1,002 offline Markdown
reference entries) plus five Open Design Markdown references. A build selects
at most three relevant or user-selected references; they are bounded and
marked as untrusted data, not executed. Entries are not 1,007 independent
native tools, and some are variations on similar workflows. The Node-based
Open Design application, its daemon and its tools are **not** integrated or
run on Android in this release. See `THIRD_PARTY_NOTICES.md` for attribution.

The optional Gemini Gateway is an independent third party, not an official
Google API. It is disabled by default. If the user opts in under Providers,
the entered key is encrypted with Android Keystore; prompts and the key are
sent to that third party over HTTPS when it is selected. Its availability,
model identity and data handling have not been independently verified.

Developer resource entries open the official sites in a browser; opening a
site does not connect an account or grant app access.

## Google / third-party authentication

The app includes Google Play services authorization for Drive, Gmail and
Calendar and browser-based OAuth flows for other services. The screenshot's
Google error cannot be diagnosed or resolved from the APK alone. Its release
keystore certificate has SHA-1 `56:1F:46:3F:7E:28:F1:F1:CF:3E:1C:30:74:47:F7:4C:79:3B:00:1C`
and application ID `com.heroes.gpt`. That does not prove those values are
registered on the correct Google Cloud project or that a device actually has
this signed release installed. Google sign-in status 8 is an internal error;
certificate and client configuration are among possible checks, not a proven
cause. Google Play services authorization relies on the app being registered with the
Google Cloud project; adding a made-up `google-services.json` cannot register it.
The project owner must check the Android OAuth client, consent screen and APIs
in Google Cloud and test on an actual device.
Do not place client secrets in an Android APK or public repository.

A Google login cannot automatically authorize Discord, GitHub, Dropbox, Figma,
or any other unrelated service. Each service requires its own registered app,
its supported authorization flow and user consent; native authentication may
show an account chooser or a browser/consent screen. No unsupported account
linking or fabricated one-tap success is exposed here.

The supplied Python scripts were inspected as untrusted source rather than run
or embedded. They include third-party and undocumented endpoints, credentials
or cookies, and some disable TLS warnings; they are not verified Android model
integrations.

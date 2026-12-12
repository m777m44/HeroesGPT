# Design references, providers and account linking

## What is included

The Skills sheet lists the built-in skills alongside the existing Titan index
(1,002 offline Markdown reference entries) and five Open Design references.
It counts these as separate kinds of entries, not as 2,000 executable tools.
Both categories are enabled by default, respect the user's disabled switches,
and can be searched in the same list. Automatic mode selects only a bounded
number of relevant enabled entries; turning it off remains a user choice. A build selects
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
Calendar and browser-based OAuth flows for other services. A connected badge
is shown only after the account response is verified and the token is stored.
The app offers an explicit retry for internal and network errors; this does not
prove that Google error 8 is fixed. The screenshot's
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

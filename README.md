# SSID Notifier

An Android app that sends an HTTP request when the phone connects to a chosen Wi-Fi network.
For example, it can tell a home automation server that you've come home when the phone joins
your home Wi-Fi.

It is built to be reliable: every connection to a configured network ends in either a delivered
request or a recorded failure that is retried, and everything the app does is logged so that
nothing fails silently.

## Install

Download the APK of the [latest release](https://github.com/Johboh/ssid-notifier/releases/latest) on the phone
and open it. Android asks once if your browser may install apps.

When you open the app, it looks for a newer release here, at most once an hour, shows what is new and can
install it. A setting turns that off. The app checks that the download is complete, newer, and signed with the
same key as the app you have. Android asks once if SSID Notifier may install apps.

To try new changes before they are released, choose Beta under "Which versions to install" in the settings. You
then get the betas and the releases, whichever is newest. Android can't go back to an older version: if you choose
Stable again, you keep the beta until the next release.

Version 0.1.0 can't do this yet: update it by installing the new APK the same way as the first time.

## What you can configure

Each **rule** says what to send when the phone connects to one network:

- **Wi-Fi name (SSID)**: matched exactly, case sensitive.
- **Method and URL**: GET, POST, PUT, PATCH or DELETE to any `http://` or `https://` URL.
- **Headers**: any number, for example `Authorization: Bearer <token>`.
- **Body**: none, plain text or JSON (checked when you save). The Content-Type is set to match
  unless you set your own.

Several rules can use the same network. The editor can send a test request.

## How it works

- A foreground service watches for Wi-Fi connections and reads the network name. It shows a
  silent notification, which you can hide in the system settings.
- When the phone joins a network that has rules, the requests are sent over that Wi-Fi network
  once Android reports it as working.
- Failed requests are retried with increasing delays (15 seconds up to 15 minutes) for 24 hours,
  and again whenever a network becomes available. If a request is still failing after that, the
  app shows a notification.
- If a newer connection comes along for the same rule before an older request has gone through,
  the older one is replaced, so a late retry can't undo a newer state.
- A job runs every 15 minutes as a safety net. It catches any connection that was missed,
  restarts the monitor if it stopped, and sends anything overdue.
- The monitor starts again after a reboot and after an app update.

## Log

The gear on the main screen opens the settings, which show the version and look for updates, and
below them the log. It has two tabs:

- **Requests**: every request with its status (sent, retrying, failed, replaced) and every
  attempt with its time, HTTP status or error, and the network it went out on.
- **Events**: each time the app woke up and what it saw, sends and failures, rule changes, why
  the system stopped a job, and why earlier app processes ended (crash, force stop). Kept for 7
  days. Can be filtered to problems only.

## Permissions and settings

The main screen shows a warning, with a button to fix it, for anything that stops the app from
working:

| What | Why |
| --- | --- |
| Location, set to "Allow all the time" | Android only reveals the Wi-Fi name to apps with location access, including in the background. The app does not use your location. |
| Location turned on | The Wi-Fi name is hidden while location is off. |
| No battery optimization | Without it, the app may have no network access while the phone is idle, and can't restart its monitor from the background. |
| "Pause app activity if unused" off | Android otherwise stops apps that haven't been opened for a few months. |
| Notifications | To tell you when a request couldn't be sent. |
| Local network access (Android 17+) | Needed for endpoints on your home network, such as `192.168.x.x` or `*.local`. Without it, those requests time out. |

## Backup

The rules and the settings are part of Android's own backup, and move along when you set up a new phone. The log
and the requests that were still waiting are not. Because a rule can hold a token, the backup in your Google
account needs a screen lock, with which Android encrypts it. On the new phone, open the app once: it only starts
to watch the Wi-Fi then, and asks for the permissions.

## Requirements

- Android 12 (API 31) or later. Built and tested for Android 17 (API 37).
- Plain HTTP is allowed so that local endpoints work. The editor warns when a URL isn't encrypted.

## Building

Requires JDK 17 or later (Android Studio's bundled JDK works) and the Android SDK with API 37.2.

```sh
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # unit tests
```

Debug builds install as `com.fjun.ssidnotifier.debug`, so they can sit next to a release build.
Dependency versions are pinned in `build.gradle.kts` and `app/build.gradle.kts`.

## Releasing

The version comes from git. The commit with the tag `v0.3.0` is version 0.3.0, and seven commits later it is
`0.3.0-dev.7`. A copy without the tags is version 0.0.0.

**Beta:** every push to `main` is tested, and then signed and put in the
[pre-release `beta`](https://github.com/Johboh/ssid-notifier/releases/tag/beta). That needs a change to the app, and a
line about it under `Unreleased` in [CHANGELOG.md](CHANGELOG.md). The app shows those lines when it offers the update.

**Release:**

1. Move what is under `Unreleased` in the changelog to the new version, commit and push.
2. Push a tag with that version: `git tag v0.3.1 && git push origin v0.3.1`. Or make a release with a new tag on
   GitHub.

GitHub then runs the tests, builds and signs the APK, and adds it to the release of that tag.

The signing key is in the secrets of the GitHub environment `release`, which only `main` and tags starting with `v`
can use, and only the step that signs gets it:
`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`. To sign a build on your own computer, put
`storeFile`, `storePassword`, `keyAlias` and `keyPassword` in a file `keystore.properties` in this folder; git ignores it.

## Licence

[GNU Affero General Public License 3.0](LICENSE). Parts made by others are listed in
[THIRD_PARTY.md](THIRD_PARTY.md).

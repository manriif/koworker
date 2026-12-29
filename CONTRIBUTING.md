# Contributing

How to build, test and release Koworker. The [README](README.md) tells what it is for.

Bug reports and pull requests are welcome. For anything beyond a small fix, open an issue first
to discuss the approach.

## Building

The build needs:

- **A JDK**, 17 or later, to run Gradle. Gradle downloads the JDK of the toolchain when the
  machine lacks it.
- **macOS**, for the browser tests in WebKit, the engine of Safari. On Linux and Windows the
  build skips them.

Node.js, Yarn, Binaryen and the browser engines are downloaded by the build.

| Goal | Command |
|---|---|
| Build the plugin and run all the tests | `./gradlew build` |
| Browser tests only | `./gradlew jsBrowserTest wasmJsBrowserTest` |
| The application of the tests, in a browser | `./gradlew jsBrowserDevelopmentRun` or `./gradlew wasmJsBrowserDevelopmentRun` |
| API reference, in `docs/api/<version>` | `./gradlew :dokkaGenerate` |
| Publish to the local Maven repository | `./gradlew publishToMavenLocal :koworker-gradle-plugin:publishToMavenLocal` |

The plugin is an included build, `koworker-gradle-plugin`, so that the integration tests apply
the plugin as it is in the sources. Its tasks take the name of the build, like
`:koworker-gradle-plugin:check`.

The compiler options, the publication and Dokka are set up by
[Konventions](https://github.com/manriif/konventions). `konventions.version` names its version.

## What a change comes with

- **A test**, in the modules of `koworker-integration-tests`, when the change shows in an
  application, in a library or in their tests. [Testing](docs/testing.md) tells what the tests
  cover.
- **The checks by hand** of [Testing](docs/testing.md#checks-by-hand), when the change touches
  what they cover, and on every new version of Kotlin. Koworker relies on parts of the Kotlin
  Gradle plugin that have no stable API.
- **The documents.** [Design](docs/design.md) tells why each part is the way it is, and
  [Things to know](docs/things-to-know.md) what it costs a user.

## Public API

The plugin and the two libraries use the explicit API mode, and warnings are errors.

The public API of each one is recorded in its `api` folder. The build fails when the API no
longer matches the record. After an intended change, update the records with
`./gradlew updateKotlinAbi :koworker-gradle-plugin:updateKotlinAbi` and commit them.

## Lock files of the JS tests

`kotlin-js-store` pins the npm packages that the JS and Wasm tests run with. It is committed,
and the build fails when it no longer matches. After an upgrade of Kotlin or Konventions, update it
with `./gradlew kotlinUpgradeYarnLock kotlinWasmUpgradeYarnLock` and commit it.

## Lock file of the workflows

The workflows name the versions of the GitHub actions, and `.github/workflows/actions.lock` pins the
commit of each one. GitHub only runs these commits, and a workflow fails on an action that the file
misses. After a change to a `uses:` line, update the file with `gh actions-lock` and commit it.

The command is an extension of the [GitHub CLI](https://cli.github.com). Install it once with
`gh extension install github/gh-actions-lock`.

## Releasing

The version is `koworker` in `gradle/libs.versions.toml`.

A release is a tag made of that version, like `0.1.0`. A candidate adds a suffix, like
`0.1.0-rc1`. Pushing the tag runs two workflows:

- `Publish to Maven Central and Gradle Plugin Portal` signs the plugin and the two libraries,
  releases them to Maven Central, then publishes the plugin to the Gradle Plugin Portal.
- `Deploy Dokka to GitHub Pages` adds the API reference of that version to the `gh-pages`
  branch. The documentation link opens the last release, or the last candidate before the
  first release.

Both stop at once when the tag is not the version of the catalog.

The publication reads six secrets from an environment named `publishing`:
`MAVEN_CENTRAL_USERNAME`, `MAVEN_CENTRAL_PASSWORD`, `SIGNING_KEY`, `SIGNING_KEY_PASSWORD`,
`GRADLE_PUBLISH_KEY` and `GRADLE_PUBLISH_SECRET`.

GitHub Pages deploys from the `gh-pages` branch, folder `/`. The first run of
`Deploy Dokka to GitHub Pages` creates this branch. Turn GitHub Pages on after it, in the settings
of the repository.

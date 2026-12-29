# Show Up

An Android app for daily habits. It works offline and needs no account.

- Habits are a check-off, a count (10 pages) or timed (30 minutes).
- Unfinished habits get a reminder, then a full-screen alarm that returns until the habit is done or skipped with a reason.
- Ignored alarms get louder and more frequent. The next morning the app asks what got in the way.
- After two missed days the app offers the tiny version. Past days are never reset.

## Build

Needs JDK 21 and Android SDK 36.

    ./gradlew :app:testDebugUnitTest      # tests; add -Pshots=/some/dir to save screenshots
    ./gradlew :app:assembleRelease        # needs signing.properties, see below

`signing.properties` (not in git) holds storeFile, storePassword, keyAlias and keyPassword. Every
release must use the same key, or phones refuse the update.

## Where things are

- `push/PushPlanner.kt`: all rules for who gets pushed and when, as one pure function
- `push/Push.kt`: applies that plan to notifications and Android's alarm clock
- `data/Repo.kt`: every change to habits and entries

# Session 8 — Live smoke test

This manual smoke test starts the standalone Java application, sends a real
request to Gemini, prints the generated vocabulary game, and checks that the
translation map is saved when the application shuts down.

## Before you start

- Use Java 21 and Maven.
- Make sure `GOOGLE_API_KEY` is available to the process. In IntelliJ, add it to
  the run configuration's environment variables. Do not commit the key to the
  repository or put it in this file.
- The application needs internet access to reach the Gemini API. A live run may
  use API quota.

## Run it

1. Open a terminal in the `vocabulary-exercise-api` project directory (the
   directory containing `pom.xml`).
2. Confirm that the key is configured in the environment used by that terminal.
   Alternatively, run `VocabularyLabApplication` from IntelliJ with the key in
   its run configuration.
3. Run:

   ```powershell
   mvn exec:java
   ```

   The default request asks for an eight-word B1 vocabulary quiz about
   **Travel around a city**, starting from `street`, `station`, and `ticket`.
   You can supply a different exercise title as command-line arguments, for
   example `mvn exec:java "-Dexec.args=At the airport"`.

## What to check

- The output reports the selected Gemini model and says it is creating a
  `vocabulary_quiz` game.
- The run completes and prints a JSON game with eight vocabulary items. Each
  quiz item should include the correct answer and three wrong answers, all in
  the target language (English for the default request).
- The console may show model and tool trace lines. The run is bounded to at
  most two model requests and one batch lookup tool execution.
- After the Java process exits normally, check for
  `data/vocabulary-translations.json` under the project directory. The app
  flushes pending entries at shutdown; it also has a six-hour periodic flush
  while running.
- Run it again to confirm the map loads. Existing entries matching the same
  word and exercise title can be reused. Gemini may still add different words
  or request translations for terms not already stored.

## If it does not work

- If startup says `GOOGLE_API_KEY` is missing, configure the variable for the
  terminal or IntelliJ run configuration and try again.
- If the request fails, check internet access, API-key validity, and whether
  the selected model is available to the key. The model can be selected with
  the `GEMINI_MODEL` environment variable; the default is
  `gemini-3.1-flash-lite`.
- If the game is created but the data file is missing, check the final
  `[PERSISTENCE_FAILED]` message and the process's working directory. The data
  path is relative to the directory from which the app was launched.

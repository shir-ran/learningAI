# Session 7 observations

## Recap

### Which limits bound one agent run?
The agent allows one tool execution and up to two model requests per run.

### What does the agent count as an estimated token?
The agent estimates the serialized JSON for each model request and reply, using roughly one estimated token per four characters.

### Which future tool action needs human approval?
The approval boundary is for a consequential action involving private learner data, such as saving it or comparing it with other users’ data.

## Product brief (PDLC)

### Who is creating the game, and when does the missing-entry problem occur?
A game creator is authoring a vocabulary game. When they request a translation for a word that is not in the local dictionary, the application throws an exception instead of providing a useful translation.

### What problem does the game creator experience today?
The requested word might be missing from the local dictionary, and the creator could get an exception instead of a useful translation.

### What change do you hypothesize will help?
When the local entry is missing, look up the translation using a dictionary API. If the meaning is still uncertain or ambiguous, let the creator type a meaning or choose from a few options. This should be an edge case, not the standard path. Consider an AI-model fallback later if measurements show that the dictionary API leaves too many words unresolved.

### How will you measure whether it helped?
Track (1) the number of missing-entry requests and (2) how many of those requests require further input from the game creator. The second count divided by the first gives the creator-intervention rate. Establish a baseline, then see whether the fallback reduces that rate. Also watch for incorrect fallback translations, since a low intervention rate alone does not prove that the translation was right.

### How will you gather game-creator feedback?
Record when a game creator changes a fallback translation. Treat the change as a signal that the suggestion may have been wrong or unclear. Decide what data to retain and how to protect it before using those records to improve the fallback.

### What is in scope for the first change, and what is excluded?
In scope: try a dictionary API when the local dictionary has no entry, avoid showing the game creator an exception, and let the creator type a meaning or choose from a few candidates only when the API cannot resolve the meaning or returns an ambiguous result. Excluded for the first version: an AI-model fallback. Consider adding it later if measurements show too many missing words remain unresolved by the dictionary API. For a future edge case, consider flagging words that are unsuitable as learning material, such as slurs.

## Software delivery map (SDLC)

### Requirements

What should the game creator observe when the dictionary has no entry?
When the local dictionary misses, try the dictionary API. If it returns one translation, use it automatically. If the result is ambiguous, let the creator choose from a few options or type a meaning. If no translation is available, let the creator type one. Do not show a raw exception.

### Design

Which Java layer should handle the lookup miss? What happens to the model-call
and lookup limits?
Use a new implementation of `VocabularyLookupTool` that checks the curated in-memory map first and calls a dictionary API only when the map has no entry. This keeps the agent using one lookup interface and one logical tool execution. The dictionary API call does not consume an AI model request, but it must fit within the run's timeout. In Session 8, change the lookup result to a typed object that can represent either one translation or multiple options. The agent can use that result to prepare the appropriate response for the game creator, including asking them to choose or enter a meaning when needed.

### Implementation

Which production class or classes are likely to change?
There should be a new Class that implements `VocabularyLookupTool` and calls the dictionary API when the local dictionary has no entry.
If there is a single translation from the API - we add it to the lookup tool local map as a permanent value and might want to flag it as "requires confirmation" for a later analysis.
The agent should use that new class instead of the existing one. 
the new lookup result should be a structure like this:

```java
public record LookupResult(
        VocabularyEntry singleTranslation,
        List<VocabularyEntry> multipleOptions
) {}
```
only one of the fields can be not null, and if they are both null it means no translation was found and the creator should supply the translation.
The agent would check if singleTranslation is not null and use it for the rest of the happy flow.
and if multipleOptions is not null, it would ask the creator to choose or enter a meaning.
### Testing

Which deterministic tests prove the missing-entry behavior and protect the
successful lookup path?
All the tests for a successfull lookup-tool-use should keep the behaviour and need to assert the new result type. There should be new tests that check the cases for: 
1. missing local entry and getting a single translation from the API should result in a new entry in the map as well as a one VocabularyEntry sent to the AI model
2. missing local entry and getting multiple translations from the API should result in a list of possible entries to the AI model.
3. missing local entry and getting no translation from the API should update the request to the model to as the creator for input.
4. local entry exists should give the same result as now a one VocabularyEntry sent to the AI model.
5. API failure or timeout exception should throw an exception which the creator would see as "something went wrong - try again later" and the admin should be alerted about. The raw exception is handled internally and never shown, and the test verifies the friendly response.

### Release

How will the change be released, and how will its user-visible behavior be
communicated?
Since the application is not yet in use - the change can be released immediately, and it does not need to be communicated.
To release it we need to update the `VocabularyLookupTool` implementation to the new one that calls the dictionary API when the local dictionary has no entry.
We also need to update the UI to allow the user to choose between options or enter a translation when we cannot offer one.
If we had users already the change would need to wait to the next release version with appropriate release notes.

### Operations and maintenance

What will you monitor after release? How could creator feedback change the feature?
I would monitor the number of editing requests for fallback translations, and reports or complaints regarding the 
options to choose from response. Also, the ratio of missing-entry requests and requests requiring creator input would indicate on the quality of the chosen API.
1. If the fallback translation is often changed, it may indicate that the dictionary API is not providing accurate translations. 
2. If the options to choose from response is often reported as confusing, it may indicate that the agent's prompts need to be improved. 
In either case, I would consider adding an AI-model fallback if measurements show that the dictionary API leaves too many words unresolved.
4. Maybe we could add an event to monitor for each change the user makes to be able to later analyze the data and get more insight on how to improve translation or expand the local dictionary.

## Product decision

### Which first-release behavior did you choose for a missing entry, and why?
Do not show the creator an exception. Try a dictionary API when the local dictionary has no entry and use a single returned translation automatically. Keep creator input for unresolved or ambiguous meanings, since it should be rare. Consider an AI-model fallback later if measurements show that the dictionary API leaves too many words unresolved.

### What question or uncertainty should Session 8 resolve in the feature spec?
Define the lookup-result object for a single translation versus multiple options, how the agent asks the creator to choose or enter a meaning, and how the fallback fits the run limits. Keep screening words unsuitable for learning material, such as slurs, as a future edge case.

## Session 8 starter: behavior table

This table captures the current product decisions as a starting point for the
feature spec. Confirm the remaining details and turn each row into testable
acceptance criteria in Session 8.

| Situation | Lookup behavior/result | What the game creator sees | Detail to decide or verify |
|---|---|---|---|
| The local map contains the requested word | Return the existing local entry; do not call the dictionary API. | The current successful flow continues. | Confirm that the existing agent and lookup limits remain unchanged. |
| The local map misses and the API returns one translation | Return a single translation and add it to the local map, flagged for later confirmation. | The translation is used automatically; the creator is not asked to choose. | Define whether “permanent” means persisted across application restarts or only kept in the in-memory map. Define what the confirmation flag does. |
| The local map misses and the API returns multiple translations | Return the candidate translations as multiple options. | Ask the creator to choose one or enter a different translation. | Specify how the options reach the creator and how their choice resumes the exercise flow. |
| The local map misses and the API returns no translation | Return a no-result outcome. | Ask the creator to enter a translation. | Specify how the entered translation is validated and whether it is saved for future lookups. |
| The dictionary API fails or times out | Handle the technical failure internally; do not expose the raw exception. | Show a friendly message such as “Something went wrong. Try again later.” | Define retry behavior and how the failure is reported to an administrator. |

# Session 5 — Build one bounded tool loop

Core duration: 60 minutes, including the recap.

## Outcome

Compose the parser, validator, vocabulary lookup, follow-up payload builder,
and exercise validation into one offline-tested orchestration flow. The flow
may execute at most one tool call and make at most two model requests.

The agent is your Java class, `VocabularyExerciseAgent`. Its job is to
coordinate work that the project already knows how to do. The model proposes a
lookup and writes the exercise. The Java agent decides whether the proposed
lookup can run, supplies the result, and validates the exercise before
returning it to the caller.

## Recap before coding

Answer these in [observations.md](observations.md):

1. Which values in a tool request are controlled by the model?
2. Who decides whether the lookup actually runs?
3. Why must the original model `content` be preserved in the follow-up?
4. What stops this flow from becoming an unbounded loop?

## Follow one request through the system

Suppose the caller asks for an exercise about the river meaning of `bank`.
The caller invokes `agent.generate(...)` once. Inside that method, four
messages cross the boundary between Java and the model.

| Message | Direction | What it carries | Where it appears in the test |
|---|---|---|---|
| Initial request | Agent → model | Prompt and the declaration of `lookup_vocabulary_entry` | `sentRequests.get(0)` |
| First reply | Model → agent | A `functionCall` proposing `bank` in `English` | `bankFixture`, the first queued reply |
| Follow-up request | Agent → model | Original prompt, preserved model turn, and a `functionResponse` with “Land beside a river.” | `sentRequests.get(1)` |
| Final reply | Model → agent | Exercise JSON inside a text part | `finalReply`, the second queued reply |

Between the first reply and the follow-up request, Java performs the local
dictionary lookup. The lookup returns a `VocabularyEntry` with the definition.
The second model reply supplies the sentence, options, answer, and explanation
that become the final `Exercise`.

The lab allows two model requests and one local lookup. Each exercise targets
one term in one language, and the second reply is reserved for the finished
exercise. A second proposed call ends the operation with an error, even when
its arguments would pass validation. Two explicit `send` calls and one
`lookup` call are enough to express this flow in Java.

## 1. Preserve the proposed action and its context

Session 4's parser returned only `VocabularyLookupArguments`. The follow-up
builder also needs the full `/candidates/0/content` object so it can replay the
original model turn. Keep the entire object, including its role, all parts,
and any metadata already present in the fixture.

Introduce a small value type that keeps both together, for example:

```java
public record VocabularyToolRequest(
        VocabularyLookupArguments arguments,
        JsonNode modelContent) {
}
```

The parser returns `Optional<VocabularyToolRequest>` with three outcomes.

- A valid call returns the checked arguments together with the model content.
- A text-only reply yields an empty optional.
- Invalid JSON or an invalid tool call fails before any lookup can run.

To test the handoff, pass `toolRequest.modelContent()` into the payload builder.
Compare the resulting model turn in the follow-up against the original
`/candidates/0/content` from the fixture.

## 2. Connect the agent to a fake model

`ToolCallingModelGateway` defines one method.

```java
JsonNode send(JsonNode request);
```

The argument is the complete outgoing JSON payload. The return value is the
complete model reply, which lets the agent inspect its parts for a tool call
or text. The agent builds the payloads. The gateway exchanges them for replies.
The existing exercise-only `LanguageModelGateway` serves the earlier flow.

In [`testSend()`](../../src/test/java/dev/learning/vocabulary/ToolCallingModelGatewayTest.java),
the lambda implements this interface. It takes a snapshot of each outgoing
request in `sentRequests` and returns the next item from `replies`. Queue the
parsed `bankFixture` first and the exercise reply second. The local
`finalReply` built by putting `exerciseJson` in a `text` part has the second
reply's shape. A payload whose root is `contents` and whose last turn contains
`functionResponse` belongs on the outgoing side of the exchange.

Creating the lambda only sets up the test. It starts recording requests when
the agent calls `gateway.send(...)` inside `generate(...)`.

## 3. Implement `VocabularyExerciseAgent`

The constructor takes a `ToolCallingModelGateway` and a
`VocabularyLookupTool`. Inside `generate`, the prompt tells the model what
exercise to write, and `targetWord` gives Java the expected answer for final
validation. If your method also takes `language`, you can use it when composing
the prompt. For the local lookup, pass the argument object returned by the
parser.

### 3A. Build and send the initial payload

Use Jackson to put the prompt at `/contents/0/parts/0/text` and the loaded tool
declaration at `/tools/0/functionDeclarations/0`.

```java
var initialPayload = mapper.createObjectNode();
initialPayload.putArray("contents").addObject().put("role", "user")
        .putArray("parts").addObject().put("text", prompt);
initialPayload.putArray("tools").addObject()
        .putArray("functionDeclarations")
        .add(VocabularyLookupToolDefinitionLoader.load(mapper));

var firstReply = gateway.send(initialPayload);
```

These lines go inside the agent. In the test, this call records the first
outgoing request and returns the parsed `bankFixture`.

### 3B. Parse, look up, and return the result

The gateway returns a Jackson tree and the current parser accepts a string, so
use `firstReply.toString()`. The core exercise expects a tool call in this
first reply. Use `orElseThrow` with a clear message if the call is missing.

```java
var toolRequest = VocabularyToolCallParser.parse(firstReply.toString())
        .orElseThrow(() -> new IllegalStateException("Expected a vocabulary lookup"));
var entry = lookupTool.lookup(toolRequest.arguments());
var followUp = GeminiToolResponsePayloadBuilder.buildPayload(
        prompt, toolRequest.modelContent(), entry);
var secondReply = gateway.send(followUp);
```

The parser checks the call and creates the `VocabularyLookupArguments` that
`lookup` expects. The builder then places the dictionary entry in the
`functionResponse`. In the test, the second `send` records that payload and
returns the queued exercise reply.

### 3C. Read the final exercise and stop

Inspect the parts at `/candidates/0/content/parts` in `secondReply`. Check all
parts for a `functionCall` before accepting any text. If there is another
call, throw an `IllegalStateException` that explains the one-lookup limit.

For the happy-path fixture, the first part's `text` field is a JSON string
containing the exercise. Read the text and use
`mapper.readValue(exerciseText, Exercise.class)`. Fail clearly if the text is
missing or the exercise JSON cannot be read. Then call
`ExerciseValidator.validExercise(exercise, targetWord)`. If the list of
validation errors is empty, return the exercise. Otherwise, surface the
errors to the caller. The existing `VocabularyExerciseService` shows how to
handle parsing and validation errors.

## 4. Prove the boundary with deterministic tests

Complete the happy-path test starting from `testSend()`. Seed an
`InMemoryVocabularyLookupTool` with `bank`, `English`, `noun`, and
“Land beside a river.” Construct the agent with `fakeModel` and the lookup
tool, then call `generate` once. To count lookups, wrap the seeded tool in a
lambda that records the arguments and delegates to the real in-memory lookup.
Check the following after `generate` returns.

- the fake model received exactly two requests;
- the lookup ran exactly once;
- the second request contains the preserved model turn;
- its `functionResponse` contains “Land beside a river.”;
- the returned exercise passes `ExerciseValidator`.

The definition in the follow-up is at
`/contents/2/parts/0/functionResponse/response/definition`. Use
`sentRequests.get(1).at(path).asText()` to read it.

For the stopping test, queue the `bankFixture` twice. Use `assertThrows` around
the call to `generate`. Then check for two recorded model requests and one
recorded lookup. Together those assertions show that the agent stopped when
it saw the second proposal.

## Offline acceptance checks

- [ ] A parsed tool request retains both validated arguments and model content.
- [ ] The happy path uses two model requests and one lookup.
- [ ] The trusted definition is present in the follow-up payload.
- [ ] A repeated tool request stops at the configured boundary.
- [ ] A malformed or semantically invalid final exercise is rejected.
- [ ] The complete Maven test suite remains green without calling Gemini.

## Optional second hour

Support the zero-tool path: if the first response already contains a valid
final exercise, return it after validation and prove that the lookup was not
called. Then add the real Gemini adapter behind the tested model seam and make
one small live request. Keep the same hard limits; the network adapter must not
own the loop.

Record the final test counts and design decisions in
[observations.md](observations.md).


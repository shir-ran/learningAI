# Session 6 — Add production controls to an agent

Core duration: 60 minutes, including the recap.

## Outcome

Make the Session 5 vocabulary agent predictable to operate. Add explicit
limits for model requests, tool executions, elapsed time, and application
budget. Record a concise trace of each step and identify which actions need
human approval.

The existing agent already has a useful starting bound: at most two model
requests and one vocabulary lookup. This session makes those limits explicit
and observable, then tests that the agent stops when a limit is reached.

## Recap before coding

Answer these in [observations.md](observations.md):

1. What does the Session 5 agent do after the first model reply?
2. Which code enforces the one-lookup limit?
3. What evidence in the tests shows that a second lookup was not executed?
4. Which failures should be returned to the caller instead of retried?

## The controlled flow

```text
caller request
   |
   v
start run budget and trace
   |
   v
model request 1 -> validate proposed tool call -> check remaining time/budget
   |
   v
execute at most one approved read-only lookup
   |
   v
model request 2 -> reject another tool call -> validate final exercise
   |
   v
return result, trace summary, or a clear failure
```

The limits are policy for the application, not suggestions for the model. The
model can propose an action, while Java decides if another model or tool step
fits within this run's limits.

## 1. Define a run policy

Create a small immutable configuration, for example:

```java
public record AgentRunPolicy(
        int maxModelRequests,
        int maxToolExecutions,
        Duration timeout,
        int maxEstimatedTokens) {
}
```

Choose concrete values suitable for the small lab. Preserve the current
behavior of two model requests and one tool execution. Add a modest timeout
and an estimated-token ceiling. Explain in observations which limits are hard
stops and which are estimates.

Do not add retries as a way to hide a timeout or exhausted budget. If a request
cannot finish within the policy, stop and return a clear failure.

## 2. Put the limits at the model/tool boundary

Track usage for one call to `VocabularyExerciseAgent.generate(...)`:

- increment the model-request count immediately before each gateway call;
- increment the tool-execution count immediately before running a tool;
- check the elapsed-time deadline before starting another operation;
- estimate prompt and response size with a documented, intentionally simple
  method, such as character count divided by four;
- stop before a call or tool execution that would exceed the configured cap.

Keep the bound close to the code that performs the action. A rejected second
tool call must not increment the execution count because the tool never ran.

The estimated-token measure is a teaching approximation. It is useful for
reasoning about a budget, but it does not report provider billing tokens.

## 3. Add a small trace

Record structured events for the important transitions, such as:

- run started;
- model request sent and response received;
- tool requested, validated, and executed;
- final exercise accepted;
- run stopped because of an error or limit.

Use a small in-memory trace object or an injected trace sink. Include elapsed
time and the relevant counts. Do not record API keys or unnecessary prompt
content. For this session, tests can inspect the trace directly without adding
a logging or metrics dependency.

## 4. Mark the approval boundary

The existing vocabulary lookup is read-only and can run under the current
policy. Add a short design note for a hypothetical future write action, such
as saving a learner's result. State that Java must require explicit approval
before executing a consequential or externally visible action. The model's
request alone does not authorize it.

Keep this boundary visible in the code design. A future mutating tool should
have an authorization decision before its implementation is called.

## 5. Test the controls offline

Extend the fake gateway and recording lookup patterns from Session 5. Add
deterministic cases for:

1. the ordinary happy path stays under all configured caps;
2. a second proposed tool call stops after two model requests and one lookup;
3. an already-expired deadline prevents the first model call;
4. an exhausted estimated-token budget prevents the next model or tool step;
5. trace events accurately reflect completed and rejected work.

Use an injectable clock or deadline source for timeout tests so they do not
sleep. Keep every test offline.

## Completion checklist

- [ ] The run policy makes request, tool, timeout, and estimated-token limits
  explicit.
- [ ] The agent stops before exceeding a limit.
- [ ] Usage counts describe executed work accurately.
- [ ] Trace events show the run's important transitions and outcome.
- [ ] Tests cover normal completion and limit failures without sleeping or
  calling Gemini.
- [ ] The approval rule for future write actions is documented.
- [ ] The full Maven test suite passes.

## Optional second hour

Add a small structured logging adapter or metrics interface around the trace
events. Keep sensitive prompt contents and credentials out of logs. If you
make a live Gemini call, use a short request and keep all configured limits in
force.

Record decisions, limit values, and test results in
[observations.md](observations.md).

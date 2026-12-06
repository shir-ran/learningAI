# Session 6 observations

## Recap

### What does the Session 5 agent do after the first model reply?
checks for a tool request and if it is there it uses the lookup service. and sends the lookup entry back to the model together we the context of the session.

### Which code enforces the one-lookup limit?
the search for "functionCall" in the parts of the final reply.
### What evidence shows that a second lookup was not executed?
the use of the "functionCall" search in the final reply and the test that checks for the number of lookups executed.

### Which failures should be returned instead of retried?
invalid tool arguments, a missing dictionary entry, and a semantically invalid exercise should also surface as clear failures.

## Run policy

### What limits did you choose, and why?
Model requests: 2 per exercise. The flow needs one request to ask for a lookup and one to get the finished exercise.
Tool executions: 1 per exercise. The exercise targets one word, so one dictionary lookup is enough.
Timeout: 30 seconds for the whole run. Stop if both model interactions and the lookup can’t finish in that time. Each network call should also have its own timeout so it can’t run past the overall deadline.
Estimated tokens: 4,000 per run. This is a practice ceiling for the combined prompt and replies, estimated using the session’s simple method. It is not an exact provider billing limit.

### Which limits are hard stops, and which are estimates?
model requests, timeout and tool executions are hard limits, the other is an estimation.

### How did you estimate token use?
the agent currently estimates tokens as serialized JSON characters ÷ 4

## Tracing and approval

### Which events does the trace record?
The console trace prints `MODEL_REQUEST_SENT`, `TOOL_EXECUTED`, `EXERCISE_ACCEPTED`, and `RUN_FAILED` events with a short status message.

### Which information should the trace omit?
Prompts, learner data, and API keys.

### What future tool action would require explicit human approval?
any saving of user private data - or comparing user data to other users.

## Verification

### Which offline cases did you run?
1 model request limit, 0 tool request limit, 31 seconds timeout, token overuse

### What are the observed model request and tool execution counts?
total count is failures: 7, model requests: 10, tool executions: 4, exercise accepted: 1

### What was the final Maven test count?
59 tests

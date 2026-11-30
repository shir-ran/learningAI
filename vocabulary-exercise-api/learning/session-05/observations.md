# Session 5 observations

## Recap

### Which values in a tool request are controlled by the model?
term and language are the two arguments Gemini supplies, for example bank and English. Gemini also proposes the tool name, which Java checks against the one allowed name, lookup_vocabulary_entry.

### Who decides whether the lookup actually runs?
The Java code. Java checks that the tool name is lookup_vocabulary_entry, that term and language are strings with no extra arguments, and that both values pass the lab’s validation rules. Then it looks up the (language, term) pair in the local map.

### Why must the original model `content` be preserved in the follow-up?
we want to make the model's life easier by not making it keep an open session - so in order to give it the entire context we need to send to it the history of the interaction as well.

### What stops this flow from becoming an unbounded loop?
One lookup is enough for this lab because each exercise targets a single term in a single language. The limit also gives Java a predictable stopping point: after returning the dictionary entry, it expects a final exercise.

## Design decisions

### What does the model seam accept and return, and why?

### Where are the model-request and tool-execution limits enforced?

### How is a second tool request represented as a failure?

### Which existing validation logic did the agent reuse?

## Verification

### Which offline cases did you run?

### How many model requests and tool executions occurred in each case?

### What was the final Maven test count?

### What remains open before a live Gemini call?

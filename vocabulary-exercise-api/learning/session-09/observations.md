# Session 9 observations

## Recall

### What does `items` contain, and why does Java validate it?
items is the array of objects for the game that we build - it includes the question, the multiple answers, the correct answer and optional explanation. Java can validate some of the objects for structure conditions and equality conditions.

### What limits apply to model requests and tool executions?
The limit is to one execution tool and 2 model calls.

### What did the live smoke test and console diagnostics reveal?
That we can create the game json according to the request and that we stand within the limits we defined.

## Inception

### What is the creator trying to achieve in the quiz flow?
The creator is trying to create a game that helps the final user practice vocabulary in a different language to her native language in minimal effort.

### What acceptance criterion should cover a response with `vocabulary_quiz` instead of `items`?
We handle the response as an error and log it accordingly - to the creator we show an error message and ask to try again later.

### What did the AI ask you to clarify? What did you decide and why?
The AI asked me to choose how to treat a wrong response from the AI model. I decided to use the first option of a reject.
If a simple request for the structure of the response of the AI model is wrong, I don't trust the part of the response that are semantic and can only be judged by a human.

## Construction

### What small unit of work did the AI propose?

| Proposed change     | Java class                   | Offline evidence | Your decision        |
|---------------------|------------------------------|------------------|----------------------|
| reject the response | VocabularyGameJsonValidator  | Supply JSON with vocabulary_quiz and verify validation fails  | I accept this option |

### How does the decision affect the model-request limit?
It does not affect the model-request limit, since we are not making any additional requests to the model.

## Operations

### What would you monitor after release?
How many model requests received invalid json field names. If it is more than 1% we need to recheck the prompting or other factors that can affect the response of the model.

### Who should see diagnostic details, and what should happen after a failure?
only the developer or system admin should see the diagnostic details, after a failure we log the specific details of the failure and send a friendly warning message to retry later.

### What finding would make you revisit the spec?
If we find that the model is returning invalid json field names more than 1% of the time, we need to revisit the spec and check if we need to change the prompting or other factors that can affect the response of the model.

## Review

### Which AI suggestion did you accept or change, and what evidence informed you?
I accepted the AI suggestion to reject response with wrong field name. I don't want to use the model again with the same prompt and settings in hopes to get a correct json. I want to mointor the number of wrong responses and act accordingly. In my experience so far the model always returned responses in the requested structure and format so that should not be a common error.

## copilot suggestions:
### Inception
Creator's Goal: Ensure the quiz response adheres to the contract by using the correct field name items instead of vocabulary_quiz.
Decision: Reject responses with vocabulary_quiz instead of items to maintain schema integrity and avoid relying on potentially incorrect model outputs.
Reason: Trust in the model's response is reduced if the structure is incorrect. Monitoring invalid responses will help identify recurring issues.
### Construction
Proposed Unit of Work: Update VocabularyGameJsonValidator to reject responses with vocabulary_quiz and log the error.
Java Classes:
VocabularyGameJsonValidator: Updated validation logic.
VocabularyGameJsonValidatorTest: Added test cases to validate the new behavior.
Effect on Model-Call Limit: No additional model requests are made, so the limit is unaffected.
### Operations
Monitoring: Track how often invalid JSON field names are returned. If the rate exceeds 1%, revisit the prompt or other influencing factors.
Diagnostics: Restrict access to logs to developers or system admins. Logs should exclude sensitive information like API keys.
Response to Failures: Log the error, notify the user with a friendly message, and retry only if appropriate.
### Review
Accepted Suggestion: Reject invalid responses with vocabulary_quiz instead of items.
Reason: Ensures schema integrity and avoids unnecessary retries.

I tried to ask both copilot and kiro to find gaps and suggest improvements. Kiro was more thorough and found more gaps than copilot. Copilot focused on the specific issue of rejecting invalid responses, while Kiro provided a broader analysis of the implementation and testing gaps. Copilot could not read the entire project so I fed it specific files - Kiro read the entire project so it had a better full picture to work with.

Kiro provided a more detailed implementation plan, while Copilot identified a potential translation consistency gap and made an incorrect claim about expansion validation
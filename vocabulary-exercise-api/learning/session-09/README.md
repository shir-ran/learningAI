# Session 9 — Work through AI-DLC

Core duration 60 minutes.

## Outcome

Use the vocabulary-game feature from Session 8 to practise the AI-Driven Development Life Cycle (AI-DLC). You will review AI proposals, make the decisions, and plan how to check the feature after release. Record your decisions in [observations.md](observations.md).

AWS describes three phases in its [AI-DLC overview](https://aws.amazon.com/blogs/devops/ai-driven-development-life-cycle/). We will use those phases for a small review of work that already exists.

| Phase | What happens in this lab |
|---|---|
| Inception | AI drafts requirements and questions. You confirm the intended creator experience and scope. |
| Construction | AI proposes a design, code changes and tests. You review the choices and validate the result. |
| Operations | AI helps prepare deployment and monitoring steps. You decide what to observe and how to respond. |

The cycle can repeat when a test or feedback reveals a problem. Keep decisions and evidence in the repository so the next session can use them.

## 1. Recall Session 8

Answer the first questions in [observations.md](observations.md). Review the [feature spec](../session-08/observations.md) and the [smoke-test guide](../session-08/smoke-test.md). Recall why Java validates the model's JSON even when the prompt describes the format.

## 2. Inception

Ask an AI assistant to summarize the creator's goal and propose acceptance criteria for one case: a quiz response uses `vocabulary_quiz` where the contract requires `items`. Ask it to list uncertainties before proposing changes.

Review the proposal against the spec. Decide whether Java should reject the response, rename the field, or ask for another model response. Consider the two-request limit and the meaning of each quiz item's `question`. Record the decision and why you chose it.

## 3. Construction

Ask the assistant to propose one small unit of work for your decision. Have it identify the Java classes, an offline test, and any effect on the model-call limit. Review the plan before changing code.

Compare the plan with `VocabularyGamePromptBuilder` and `VocabularyGameJsonValidator`. The prompt now names `items` explicitly, and the validator checks the returned structure. Record what is already implemented and what evidence would prove your chosen behavior. If you make a change, use a fake gateway to test it without calling Gemini.

## 4. Operations

Use the successful smoke test and the earlier schema error as evidence. Ask the assistant to draft a short operating checklist. Choose what to monitor when Gemini rejects a request or returns invalid game JSON. Include who can inspect console diagnostics and what to do after a failure. Keep API keys out of diagnostics.

Record one signal, one response, and one reason to revisit the spec. The lab runs locally, so describe how you would collect the signal if the feature were deployed.

## 5. Review

Compare the AI's proposals with your decisions. Note one suggestion you accepted or changed and the evidence behind that choice. Save the result in [observations.md](observations.md).

## Optional second hour

Try the same spec in Kiro or Claude Code. Save the proposed plan and compare how each tool asks for clarification, follows the spec, and proposes tests. The next topic is project guidance and steering.

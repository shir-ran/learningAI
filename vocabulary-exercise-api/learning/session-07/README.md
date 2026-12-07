# Session 7 — Plan a feature with PDLC and SDLC

Core duration: 60 minutes.

## Outcome

Use the Product Development Life Cycle (PDLC) to decide which game-creator
problem to solve and how to tell whether the change helps. Use the Software
Development Life Cycle (SDLC) to map the selected feature through engineering
work, release, and ongoing operation.

The feature for this session is a clearer experience for a game creator when
the vocabulary dictionary has no entry for a requested word. The learner uses
the finished game and should not encounter this authoring-time problem. The
current in-memory lookup throws `NoSuchElementException`. The agent currently
propagates that failure, so the application does not yet provide a
deliberately designed creator outcome for a dictionary miss.

This session is about defining the product outcome and mapping the delivery
work. The next session will turn those decisions into a detailed, testable
feature spec using Spec-Driven Development (SDD).

## Recap

Answer these in [observations.md](observations.md):

1. Which limits bound one agent run?
2. What does the agent count as an estimated token?
3. Which future tool action needs human approval?

## 1. Start with the product problem

PDLC concerns the product outcome over time. It asks who has the problem, how
important it is, what change might help, how to measure the result, and what
to learn after release. Organizations use different named phases. For this
exercise, work through these questions rather than treating one phase list as
a universal standard.

Write a short product brief containing:

- **Creator and situation** — who is creating the game and when a missing
  dictionary entry interrupts that work;
- **Problem** — what the creator experiences today when the requested term is
  absent;
- **Hypothesis** — what improvement could make that experience clearer;
- **Success measure** — one observable measure, with a target or a plan for
  establishing a baseline;
- **Feedback plan** — how you would learn whether creators understand the
  outcome and what they do next;
- **Scope** — what this first change includes and one reasonable exclusion.

Keep the measure tied to the creator outcome. “The endpoint returned HTTP
200” may be an engineering check, but alone it does not show whether the
creator understood what happened.

## 2. Map the work through the software lifecycle

SDLC concerns how the software change is delivered and maintained. Fill in a
small lifecycle map for the same feature:

| SDLC activity | Question to answer for this feature |
|---|---|
| Requirements | What should the game creator observe when the dictionary has no entry? |
| Design | Which Java layer should translate a dictionary miss into the chosen outcome? What should happen to the model-call and lookup limits? |
| Implementation | Which production class or classes would change? |
| Testing | Which deterministic tests would prove the behavior and preserve the existing successful lookup? |
| Release | How would you make the change available and communicate any user-visible behavior change? |
| Operations and maintenance | What would you monitor, and how would creator feedback guide a follow-up? |

PDLC and SDLC overlap in practice. Product feedback can restart discovery and
change requirements. SDLC planning helps estimate and deliver a product
experiment. For this exercise, use PDLC to state the desired outcome and SDLC
to plan how software will support it.

## 3. Make the boundary explicit

The dictionary miss is a valid business outcome, not invalid tool arguments.
The Java application still owns the decision about how to handle it. The
product direction is to use a fallback source when the local dictionary has no
entry. Decide whether that fallback should be:

- another AI model request that proposes the translation;
- an external dictionary API;
- or a sequence that tries one source and then the other.

The creator should not see a raw exception. If the fallback cannot determine a
meaning, or the word is ambiguous, the creator should be able to provide a
meaning or choose from a small set of candidates. Treat creator input as a
rare exception path, not the normal path. Consider how that review step fits
the current one-tool and two-model-request limits. Record the questions and
trade-offs for the next session. Do not write the detailed acceptance-criteria
spec yet. That is the focus of Session 8.

## Deliverable

Complete a one-page product brief and lifecycle map in
[observations.md](observations.md). Another developer should be able to tell
what creator problem you chose, how you will measure success, what code and
tests are likely involved, and what you will review after release.

## Optional second hour

Compare two possible success measures. Explain what each one can and cannot
tell you. Revise your feedback plan to distinguish a creator who sees the
message from a creator who understands it and successfully continues.

# AI Backend Learning Lab

This repository contains a small, Java-first learning project for integrating
LLMs into backend applications. The example domain is vocabulary practice.

The project is intentionally small. It is a lab for learning one AI capability
at a time, not a complete language-learning product.

## Learning format

Each topic is split into a 60-minute core session and, when useful, an optional
second hour. A session normally contains:

1. recall questions and a short summary of the previous session;
2. one new concept;
3. one focused Java implementation;
4. deterministic tests and observations;
5. an optional extension that does not block the next session.

The project uses short prompts, synthetic vocabulary data, and a small number of
live model calls so the learning process remains inexpensive.

## Completed and current sessions

| Session | Topic | Main outcome | Status |
|---|---|---|---|
| [1](vocabulary-exercise-api/learning/session-01/README.md) | From prompt to Java integration | Called Gemini from Java, isolated the model behind a gateway, and handled connectivity, timeouts, retries, model selection, and API-key configuration. | Complete |
| [2](vocabulary-exercise-api/learning/session-02/README.md) | Structured output and semantic validation | Added a JSON Schema, Jackson deserialization, Java business validation, fake-model tests, and a small live integration experiment. | Complete |
| [3](vocabulary-exercise-api/learning/session-03/README.md) | Prompt evaluation and regression testing | Versioned prompts, created a fixed evaluation dataset, separated automated checks from a human rubric, and compared two prompt versions. | Complete |
| [4A](vocabulary-exercise-api/learning/session-04a/README.md) | Safe tool contract | Defined typed tool arguments and results, a Java-owned interface, a model-visible function declaration, the trust boundary, and business validation for model-generated arguments. | Complete |
| [4B](vocabulary-exercise-api/learning/session-04b/README.md) | Parse and validate a tool request | Parsed proposed lookups, handled text-only replies, and tested argument validation offline. | Complete |
| [4C](vocabulary-exercise-api/learning/session-04c/README.md) | Execute a read-only vocabulary lookup | Executed validated lookups and built the three-turn payload that returns a tool result to Gemini. | Complete |
| [5](vocabulary-exercise-api/learning/session-05/README.md) | Build one bounded tool loop | Orchestrated a validated lookup and final exercise with a two-request, one-tool limit. | Complete |
| [6](vocabulary-exercise-api/learning/session-06/README.md) | Add production controls to an agent | Added explicit step and time limits, a run budget, console trace events, and a human approval boundary. | Complete |
| [7](vocabulary-exercise-api/learning/session-07/README.md) | Plan a feature with PDLC and SDLC | Define the creator problem and success measure, then map a missing-entry improvement through the software lifecycle. | Complete |
| [8](vocabulary-exercise-api/learning/session-08/README.md) | Specify the vocabulary-game flow | Define and implement the game contract, translation storage, validation, and smoke test. | Complete |
| [9](vocabulary-exercise-api/learning/session-09/README.md) | Work through AI-DLC | Review the feature through inception, construction, and operations. | Current |

## Current session

Open [Session 9 — Work through AI-DLC](vocabulary-exercise-api/learning/session-09/README.md).

## Upcoming path

1. Apply spec-driven development and AI-DLC to the missing-entry feature.
2. Compare Kiro and Claude Code on the same spec. Practice steering, skills,
   and hooks.
3. Explore MCP. Optionally compare multi-agent designs and retrieval-augmented
   generation.

## Planned sessions on AI-assisted software delivery

These sessions use one feature throughout. When a vocabulary lookup has no
matching entry, give the learner a clear message and preserve the one-lookup
limit from Session 5.

| Session | Concepts | Hands-on outcome |
|---|---|---|
| [7](vocabulary-exercise-api/learning/session-07/README.md) | **PDLC** (Product Development Life Cycle) and **SDLC** (Software Development Life Cycle) | Use PDLC to define the learner's problem, choose a success measure, and plan how to gather feedback. Use SDLC to map the same feature through requirements, design, implementation, testing, release, and maintenance. |
| From requirements to tests | **SDD** (Spec-Driven Development) | Write a short feature spec with acceptance criteria for a successful lookup, a missing entry, and a repeated tool request. Turn those criteria into design decisions, implementation tasks, and JUnit tests. See [Kiro Specs](https://kiro.dev/docs/specs/). |
| AI-assisted delivery | **AI-DLC** (AI-Driven Development Life Cycle) | Walk the feature through AWS's inception, construction, and operations phases. Review AI-drafted requirements, verify the implementation with tests, and write down what to monitor after release. See [AWS AI-DLC](https://aws.amazon.com/blogs/devops/ai-driven-development-life-cycle/). |
| Coding with project context | **Kiro**, **Claude Code**, and **Steering** | Give both tools the same spec and compare their plans and test proposals. Write Kiro steering and Claude Code project instructions that capture two lab conventions, such as keeping tests offline and preserving the one-lookup limit. See [Kiro Steering](https://kiro.dev/docs/steering/) and the [Claude Code overview](https://code.claude.com/docs/en/overview). |
| Reuse and automation | **Skills** and **Hooks** | Package the lab's test-review checklist as a reusable agent skill. Configure a hook to run a focused Maven test after an edit and inspect the result. Practise when to give the agent project guidance, when to invoke a workflow, and when to run an action automatically. See [Kiro capabilities](https://kiro.dev/docs/how-kiro-works/), [Claude Code skills](https://code.claude.com/docs/en/skills), and [Claude Code hooks](https://code.claude.com/docs/en/hooks-guide). |

## Cost policy

- Start with a Google AI Studio free-tier project.
- Use short prompts and short responses.
- Do not enable billing for the learning project unless explicitly needed.
- Never commit an API key.
- Use synthetic vocabulary data only; do not send personal or confidential data.

## Project layout

```text
vocabulary-exercise-api/             Small Java lab application
vocabulary-exercise-api/learning/    Session notes and exercises
```


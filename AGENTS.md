# MAD Utilities

## MAD development and QA

Read HANDOFF.md and QA.md before changing behavior. Work on development. Treat the current request and current source as authoritative. Inspect the equivalent feature in the other MAD development branches and the Core contracts. State the outcome and observable acceptance criteria. Implement, challenge your implementation, run checks, repair failures and repeat. Use established behavior to decide routine details. Ask only when a meaningful gameplay or compatibility choice remains ambiguous, permission is needed or a concrete blocker cannot be resolved.

Leave a regression test for each reproducible defect. Review the final diff independently against the original goal, including related workers. Update HANDOFF.md with evidence, residual risks and the next useful check. Distinguish source review, JVM checks, server GameTests and player observations. Never claim a scenario passed solely because the JAR built.

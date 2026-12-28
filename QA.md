# MAD quality review

Use this checklist for every feature and bug fix. Record results in HANDOFF.md. Keep the automated cases with the module that owns the rule.

1. Identify who owns each state change and which modules consume it. Read Core and the closest two existing implementations on development. Compare the target Minecraft version and loader before borrowing behavior. Keep optional integrations optional.
2. Write an expected result before testing. Trace a normal trip, then try to break each transition. Exercise zero, one, threshold minus one, threshold, threshold plus one, capacity and overflow. Change one input during travel. Repeat with two actors in opposite tick orders.
3. Check conservation. Track on-hand, reserved, in transit, delivered, pending and returned counts. Repeat a callback, remove the destination, disable a worker, change shifts and reload before and after handoff. Confirm progress after recovery. Preserve player edits and old saves.
4. For world behavior, verify loaded and entity-ticking chunks separately. Pause safely on unknown state. Check both directions across chunk borders, snow heights, slabs, doors, fluids, headroom, actual entity dimensions and carried loads. Bound searches and retries. Avoid force loading and per-tick world scans. Use a real server for collision, scheduling and navigation claims.
5. Try to disprove the fix. Inspect other consumers, stale snapshots, cancellation, double counting and client/server authority. Convert the smallest counterexample into an executable regression. Check that it fails before the repair when feasible. Run the module build and affected consumers, inspect failures, repair and rerun. Do not weaken expectations to make a test pass.
6. Report the commit, exact tests run, results and untested cases. Escalate only unresolved design tradeoffs. Keep release promotion separate.

## Running checks

Use the repository wrapper and the JDK in its build workflow. Run `bash gradlew clean build`. For Core consumers build the matching Core first and supply `-PmadCoreJar=/absolute/path/to/core.jar` where supported. Inspect the workflow for the actual command. The build runs the module checks and validates the QA matrix. A matrix entry describes a test obligation. It does not count as a passing runtime test.

## Module scenarios

### MyAdvantage

- Use the empty hand in Creative and Survival. Check the intended mode-specific behavior with no unexpected inventory mutation.
- Reconnect after changing game mode. Recompute permissions from server state without stale client actions.

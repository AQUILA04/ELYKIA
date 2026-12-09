# Implementation Plan

## Context

**Bug:** After carnet verification (RM) and commercial acceptance (web frontend), the tontine delivery order form on the mobile app shows inflated amounts in OFFLINE mode.

**Concrete example — DEBORAH EKLOU (Code 03059):**
- Expected available balance: **55 000 F CFA**
- Displayed offline (available, prévisionnel, plafond): **90 200 F CFA**

**Root cause hypothesis (to confirm via exploration):**
`calculateMemberStatus()` in `tontine-calculation.service.ts` separates collections into `regular` (non-delivery) and `topUps` (delivery-top-up, `isDeliveryCollection = true`). After computing `availableBudget` from regular collections, it adds `topUpAmount` unconditionally at the end. If the server's `availableContribution` already includes those delivery-collection amounts (because the carnet/commercial acceptance updated the server balance to reflect them), and the mobile then recalculates from local collections (which still include those delivery-collections as `isDeliveryCollection = true`), the top-up amount is counted twice.

**Files of interest:**
- `mobile/src/app/core/services/tontine-calculation.service.ts` — `calculateMemberStatus()`
- `mobile/src/app/core/services/tontine-allocation.mapper.ts` — `mapApiMemberToLocal()`
- `mobile/src/app/core/services/tontine-write.service.ts` — `replayLocalAllocation()`
- `mobile/src/app/core/services/database.service.ts` — `saveTontineMembers()`, `reapplyPendingSocietyShares()`
- `mobile/src/app/features/tontine/pages/delivery-creation/delivery-creation.page.ts` — `loadMemberData()`

---

- [ ] 1. Write bug condition exploration test
  - **Property 1: Bug Condition** - Delivery-collection double-counting inflates offline balance
  - **CRITICAL**: This test MUST FAIL on unfixed code — failure confirms the bug exists
  - **DO NOT attempt to fix the test or the code when it fails**
  - **NOTE**: This test encodes the expected behavior — it will validate the fix when it passes after implementation
  - **GOAL**: Surface counterexamples demonstrating that `calculateMemberStatus()` double-counts delivery-collections when the member's `availableContribution` already includes them
  - **Scoped PBT Approach**: Scope to the concrete failing case — a member whose server `availableContribution` already accounts for a delivery-collection, plus that same delivery-collection present locally as `isDeliveryCollection = true`
  - **Setup**: Create a `TontineMember` with `availableContribution = 55000`, `totalContribution = 60000`, `societyShare = 5000`; create local collections: one regular collection of 60 000 and one delivery-collection of 35 200 (`isDeliveryCollection = true`); session is CLOSED
  - **Reproduce**: Call `calculateMemberStatus(member, session, allCollections)`
  - **Property assertion**: `status.availableBudget` MUST NOT exceed `member.availableContribution` (55 000) when no new unsynced regular collections exist — it must equal 55 000
  - **Expected on UNFIXED code**: Test FAILS — `status.availableBudget` returns 90 200 (55 000 + 35 200) instead of 55 000
  - Run test on UNFIXED code
  - **EXPECTED OUTCOME**: Test FAILS (this is correct — it proves the bug exists)
  - Document the counterexample found: `calculateMemberStatus(member, session, collections)` with `member.availableContribution = 55000` and `isDeliveryCollection` payment of 35200 returns `availableBudget = 90200`
  - Mark task complete when test is written, run, and failure is documented
  - _Requirements: 1.1_

- [ ] 2. Write preservation property tests (BEFORE implementing fix)
  - **Property 2: Preservation** - Non-delivery-collection balance calculation remains correct
  - **IMPORTANT**: Follow observation-first methodology
  - **Setup**: Observe `calculateMemberStatus()` behavior on UNFIXED code for members whose local collections contain ONLY regular (non-delivery) collections — these must not be affected by the fix
  - **Observe**: `calculateMemberStatus(member, session, [regularCollection])` → `availableBudget` equals `totalContribution - societyShare` for V1 (matches existing unit tests in `tontine-calculation.service.spec.ts`)
  - **Observe**: `calculateMemberStatus(member, session, [])` with `member.availableContribution = 55000` → `availableBudget = 0` (no collections, V1 logic)
  - **Write property-based tests**:
    - For all members with only regular (non-delivery) collections, the computed `availableBudget` matches the mathematical result of the V1/V2/V3 algorithm (unchanged by the fix)
    - For all members with no local collections, `availableBudget = 0` regardless of `member.availableContribution` (the server value is not blindly used without recalculation)
    - `replayLocalAllocation` preserves the server `availableContribution` when `localSum < member.totalContribution` (the partial-history guard)
  - Run tests on UNFIXED code
  - **EXPECTED OUTCOME**: Tests PASS (confirms baseline behavior to preserve)
  - Mark task complete when tests are written, run, and passing on unfixed code
  - _Requirements: 2.1, 2.2, 3.1_

- [ ] 3. Fix for double-counting of delivery-collections in offline balance calculation

  - [ ] 3.1 Identify the exact double-count site in `calculateMemberStatus()`
    - Open `mobile/src/app/core/services/tontine-calculation.service.ts`
    - Inspect `calculateMemberStatus()`: the `topUps` array (collections where `isDeliveryCollection === true`) are excluded from the regular calculation, then unconditionally added back via `status.availableBudget += topUpAmount`
    - Confirm whether the server's `member.availableContribution` already includes these topUps (which it does once carnet is accepted)
    - _Bug_Condition: `isBugCondition(member, collections)` = member has synced (`!isLocal && isSync`) delivery-collections locally AND `member.availableContribution` from server already reflects them (i.e., `member.isSync === true` and `topUps.some(c => c.isSync === true)`)_
    - _Expected_Behavior: `availableBudget` returned by `calculateMemberStatus()` MUST equal the result of the allocation algorithm applied only to regular collections, without re-adding synced delivery-collection amounts that the server has already accounted for in `member.availableContribution`_
    - _Requirements: 1.1, 2.1_

  - [ ] 3.2 Apply the fix
    - In `calculateMemberStatus()`, when adding `topUpAmount` back to `status.availableBudget`, restrict the addition to **unsynced** (locally recorded, not yet sent) delivery-collections only
    - Synced delivery-collections (`isSync === true`) are already included in the server's `member.availableContribution`; recounting them inflates the offline balance
    - The fix: filter `topUps` to only `c.isLocal && !c.isSync` (local-only, not yet synced) before computing `topUpAmount` to add back
    - Verify this does not affect V1/V2/V3 internal paths (they already exclude delivery-collections via the `regular` filter)
    - _Bug_Condition: `topUps` contains synced delivery-collection(s) already baked into server's `availableContribution`_
    - _Expected_Behavior: `topUpAmount` added to `availableBudget` only counts local unsynced delivery-collections, so the displayed offline balance matches the server-authoritative value_
    - _Preservation: Regular collection calculation path unchanged; `replayLocalAllocation` partial-history guard unchanged; `mapApiMemberToLocal` fallback unchanged_
    - _Requirements: 1.1, 2.1, 2.2, 3.1_

  - [ ] 3.3 Verify bug condition exploration test now passes
    - **Property 1: Expected Behavior** - Delivery-collection double-counting inflates offline balance
    - **IMPORTANT**: Re-run the SAME test from task 1 — do NOT write a new test
    - The test from task 1 encodes the expected behavior
    - When this test passes, it confirms the expected behavior is satisfied: `calculateMemberStatus()` with a synced delivery-collection no longer inflates `availableBudget`
    - Run bug condition exploration test from step 1
    - **EXPECTED OUTCOME**: Test PASSES (confirms bug is fixed)
    - _Requirements: 1.1_

  - [ ] 3.4 Verify preservation tests still pass
    - **Property 2: Preservation** - Non-delivery-collection balance calculation remains correct
    - **IMPORTANT**: Re-run the SAME tests from task 2 — do NOT write new tests
    - Run preservation property tests from step 2
    - **EXPECTED OUTCOME**: Tests PASS (confirms no regressions in regular-collection path and `replayLocalAllocation` guard)
    - Confirm all tests still pass after fix (no regressions)

- [ ] 4. Checkpoint — Ensure all tests pass
  - Run the full test suite for the affected modules:
    - `mobile/src/app/core/services/tontine-calculation.service.spec.ts`
    - `mobile/src/app/core/services/tontine-write.service.spec.ts`
    - Any related unit tests for `delivery-creation.page.ts` and `member-detail.page.ts`
  - Confirm that `availableBudget` for a member like DEBORAH EKLOU (server `availableContribution = 55 000`, synced delivery-collection of 35 200) is now 55 000 offline, not 90 200
  - Ensure all tests pass; ask the user if questions arise

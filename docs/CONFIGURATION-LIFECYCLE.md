# NextAI configuration lifecycle

## Model + text → answer

The standalone NextAI service offers a text contract: select an approved model
route and submit text, receive an answer. No tools or autonomous actions are
part of this contract. It does not ask users to choose an internal/external
classification. Existing protected integrations retain their own contracts.

## Separate NextAI and NextShield

Standalone NextAI accepts model + text as an independent service. NextShield
remains independently deployable for reports and other use cases. NextLife
modules must route their institutional requests through NextShield upstream,
with policy decisions enforced outside the model. A separate standalone mode
must not be a workaround for institution data or inherit institutional
identity/configuration. An externally routed adapter is opt-in and its terms,
data handling and access must be verified before use.

This candidate does not remove the existing institutional gateway fail-closed
behavior. Separating the institutional upstream from the current gateway and
enabling a fully independent external deployment require distinct integration
acceptance. No production deployment is authorized by this document.

## Source and local state

- The canonical, secret-free defaults are the NextAI release's
  [catalog](../backend/src/main/resources/default-catalog.json) and
  [route definitions](../backend/src/main/resources/default-routes.json).
  Installers should pull and verify an exact approved release, not mutable HEAD.
- Each institution stores providers, models, connections and enable/disable
  choices in its own durable volume. Secrets are injected separately and are
  not in a GitHub manifest. Active connections still require approval.
- Show when a newer verified baseline is available. Preview additions,
  edits, conflicts and removals. Applying an update locally must back up
  current state first, preserve custom entries and enabled/approved choices,
  and never auto-enable an external provider. An operator can decline or roll
  back. Fetch or verification failure leaves the existing version intact.

The current tests verify isolated registry reloads and non-reactivation on a
changed route template. They do not prove full institutional Docker reinstall,
update notification, reviewed application or rollback. Those remain acceptance
gates. Synthetic data only until the owner announces production and its scope.

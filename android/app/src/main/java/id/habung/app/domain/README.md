# Domain layer (Android)

Home for use cases, business models, and repository contracts — free of Android framework dependencies.

Planned structure (TDD §8.1):

- `model/` — domain models (example: `TransactionDraft`).
- `repository/` — repository interfaces (e.g. `TransactionRepository`, `AccountRepository`).
- `usecase/` — per-feature use cases (e.g. `CreateTransactionUseCase`, `CreateTransferUseCase`,
  `ConfirmChatDraftUseCase`, `ScheduleReminderUseCase`).

Not populated yet — add them as you work on each module.

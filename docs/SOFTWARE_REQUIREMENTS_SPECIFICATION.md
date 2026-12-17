# Software Requirements Specification (SRS)

# 1. Introduction

## 1.1 Purpose

This Software Requirements Specification (SRS) defines the functional and non-functional requirements of Habung, an AI-powered personal finance management application for Android.

This document translates the product objectives and scope defined in the PRD into requirements that can guide system design, implementation, and testing.

## 1.2 Product Scope

Habung helps users manage their personal finances by consolidating financial accounts, recording transactions, monitoring budgets, and providing AI-powered financial insights.

The application supports three primary transaction input methods:

- Manual transaction entry.
- Automatic transaction collection from supported Android notifications and emails.
- Historical transaction import from supported file formats.

Habung uses transaction data to provide financial summaries, categorization, budget monitoring, and personalized insights.

## 1.3 Definitions

| Term | Definition |
|---|---|
| Financial Account | A user's bank account, e-wallet, cash account, or other supported financial account tracked in Habung. |
| Operational Transaction | A transaction that affects the account balance and operational financial summaries. |
| Historical Transaction | Imported transaction data used for financial analysis and personalization, without affecting current balances or operational totals. |
| Initial Balance | The account balance entered or confirmed by the user during account setup. |
| Pending Review | A detected transaction that requires user verification before being recorded as an operational transaction. |
| Transaction Parsing | The process of extracting transaction information from notifications, emails, or imported files. |
| Transaction Categorization | The process of assigning a transaction to a financial category. |
| Internal Transfer | A movement of funds between two financial accounts owned by the same user. |
| Duplicate Transaction | A transaction that has already been recorded or detected previously. |

---

# 2. Overall System Description

## 2.1 Product Perspective

Habung is an Android application supported by backend services, a database, and external AI services.

The system consists of the following major components:

1. **Android Application**
   - User interface.
   - Account and transaction management.
   - Notification access integration.
   - Email account authorization.
   - Historical transaction import.

2. **Backend Services**
   - User data management.
   - Transaction processing.
   - Data validation.
   - Budget and financial calculations.
   - AI service integration.

3. **Database**
   - User profiles.
   - Financial accounts.
   - Transactions.
   - Budgets.
   - Categorization data.
   - Financial insights.

4. **External Integrations**
   - Android Notification Listener Service.
   - Gmail API or other supported email integrations.
   - External AI API.

## 2.2 User Classes

The system is intended for individuals who want to manage their personal finances, including:

- Students.
- Young professionals.
- Individuals living away from their families.
- Individuals currently managing finances through spreadsheets or manual records.

All target segments are considered relevant to the MVP.

## 2.3 Operating Environment

- Platform: Android.
- Network: Internet connection required for backend synchronization, email integration, and external AI services.
- Local capabilities: Manual transaction entry and supported notification processing.
- External services: Backend infrastructure, database, email APIs, and AI APIs.

Specific minimum Android version and device requirements must be determined during technical design.

---

# 3. Functional Requirements

## 3.1 User Onboarding

| ID | Requirement |
|---|---|
| FR-001 | The system shall allow users to register and access their Habung account. |
| FR-002 | The system shall allow users to provide basic financial profile information during onboarding. |
| FR-003 | The system shall guide users through initial financial account setup. |
| FR-004 | The system shall allow users to skip optional onboarding information. |
| FR-005 | The system shall allow users to update their profile information. |

## 3.2 Financial Account Management

| ID | Requirement |
|---|---|
| FR-006 | The system shall allow users to create multiple financial accounts. |
| FR-007 | The system shall support different account types, including bank accounts, e-wallets, and cash accounts. |
| FR-008 | The system shall allow users to provide an account name, account type, and initial balance. |
| FR-009 | The system shall record the initial balance and its initialization date. |
| FR-010 | The system shall display the current balance of each financial account. |
| FR-011 | The system shall allow users to edit account information. |
| FR-012 | The system shall allow users to deactivate or remove an account, subject to transaction-history integrity rules. |

## 3.3 Transaction Management

| ID | Requirement |
|---|---|
| FR-013 | The system shall allow users to manually create income transactions. |
| FR-014 | The system shall allow users to manually create expense transactions. |
| FR-015 | The system shall allow users to record internal transfers between their financial accounts. |
| FR-016 | The system shall allow users to edit operational transaction details. |
| FR-017 | The system shall allow users to delete or void operational transactions. |
| FR-018 | The system shall support transaction attributes including amount, transaction type, date, account, category, and description where applicable. |
| FR-019 | The system shall display transaction history. |
| FR-020 | The system shall allow users to filter transactions by date, account, transaction type, and category. |

## 3.4 Automatic Transaction Collection

### Android Notifications

| ID | Requirement |
|---|---|
| FR-021 | The system shall request the user's authorization to access Android notifications through the system Notification Access settings. |
| FR-022 | The system shall process notifications only from supported and user-authorized financial applications. |
| FR-023 | The system shall attempt to extract transaction information from supported notifications. |
| FR-024 | The system shall identify transaction attributes including amount, date, transaction direction, and source account when available. |
| FR-025 | The system shall not assume that every notification contains sufficient information to create a transaction. |

### Email Integration

| ID | Requirement |
|---|---|
| FR-026 | The system shall allow users to connect supported email accounts through an authorized authentication flow. |
| FR-027 | The system shall retrieve relevant transaction-related emails from supported email providers. |
| FR-028 | The system shall process emails using supported sender, subject, and content patterns. |
| FR-029 | The system shall extract transaction information from supported email formats. |
| FR-030 | The system shall not request or store the user's email account password. |

### Transaction Validation

| ID | Requirement |
|---|---|
| FR-031 | The system shall validate extracted transaction data before recording it as an operational transaction. |
| FR-032 | The system shall automatically record a detected transaction when its critical transaction fields are sufficiently reliable and duplicate validation passes. |
| FR-033 | The system shall place a detected transaction in Pending Review when one or more critical fields cannot be reliably identified. |
| FR-034 | Pending Review transactions shall not affect account balances or operational income and expense totals until confirmed by the user. |
| FR-035 | The system shall allow users to review, correct, confirm, or dismiss pending transactions. |
| FR-036 | The system shall detect potential duplicate transactions before creating operational records. |
| FR-037 | The system shall avoid processing unrelated notification and email content as financial transactions. |

## 3.5 Historical Transaction Import

| ID | Requirement |
|---|---|
| FR-038 | The system shall allow users to import historical transaction data from supported file formats. |
| FR-039 | The system shall validate imported file structure and transaction data. |
| FR-040 | The system shall inform users when an imported file contains unsupported or invalid data. |
| FR-041 | The system shall store imported historical transactions separately from operational transactions. |
| FR-042 | Historical transactions shall not affect current account balances. |
| FR-043 | Historical transactions shall not contribute to operational income and expense totals. |
| FR-044 | The system shall use historical transaction data for financial analysis and personalization where applicable. |

## 3.6 AI-Based Transaction Categorization

| ID | Requirement |
|---|---|
| FR-045 | The system shall automatically assign categories to supported operational transactions. |
| FR-046 | The system shall use available transaction information to determine an appropriate category. |
| FR-047 | The system shall allow users to correct transaction categories. |
| FR-048 | The system shall support an uncategorized state when a reliable category cannot be determined. |
| FR-049 | The system shall use available historical financial data to improve the relevance of categorization and personalization where applicable. |

## 3.7 Budget Management

| ID | Requirement |
|---|---|
| FR-050 | The system shall allow users to create budgets for supported expense categories. |
| FR-051 | The system shall allow users to define a budget amount and budget period. |
| FR-052 | The system shall calculate spending against the applicable budget. |
| FR-053 | The system shall display budget utilization. |
| FR-054 | The system shall provide budget status information based on recorded operational expenses. |

## 3.8 Financial Dashboard

| ID | Requirement |
|---|---|
| FR-055 | The system shall display the user's total current balance. |
| FR-056 | The system shall display total operational income and expenses for a selected period. |
| FR-057 | The system shall display individual financial account balances. |
| FR-058 | The system shall display expense distribution by category. |
| FR-059 | The system shall display budget progress. |
| FR-060 | The system shall display financial summaries based on operational transaction data. |
| FR-061 | The system shall distinguish operational data from historical imported data when presenting financial information. |

## 3.9 AI Financial Assistance

| ID | Requirement |
|---|---|
| FR-062 | The system shall analyze available financial data to identify spending patterns. |
| FR-063 | The system shall generate personalized financial insights based on available transaction and budget data. |
| FR-064 | The system shall provide budget suggestions based on observed spending patterns where sufficient data is available. |
| FR-065 | The system may identify unusual spending patterns where sufficient data is available. |
| FR-066 | The system shall present AI-generated insights as informational assistance rather than guaranteed financial outcomes. |

A conversational AI chatbot is not required for the MVP.

---

# 4. Business Rules

## 4.1 Account Balance Calculation

The current balance of an account shall be calculated using:

**Current Balance = Initial Balance + Income - Expenses + Transfers In - Transfers Out**

Only operational transactions shall be included in this calculation.

## 4.2 Initial Balance

- The user must enter or confirm the actual current balance when setting up an account.
- The system shall record the initialization date.
- Operational transactions shall be applied according to their recorded dates and the account's initialization period.
- Historical transactions imported for analysis shall not modify the initial balance.

## 4.3 Internal Transfers

- An internal transfer shall decrease the source account balance.
- The same transfer shall increase the destination account balance.
- Internal transfers shall not be classified as income or expenses.
- The system shall maintain the relationship between both sides of a transfer.

## 4.4 Historical Transactions

- Historical transactions shall be stored separately from operational transactions.
- Historical transactions shall be used only for analysis and personalization within the MVP.
- Historical transactions shall not affect current balances, operational income, or operational expenses.

## 4.5 Automatic Transaction Processing

The system shall distinguish between transaction extraction confidence and categorization confidence.

**Transaction extraction confidence:**
- If critical transaction fields are reliable and duplicate validation passes, the transaction may be recorded automatically.
- If critical transaction fields are uncertain, the transaction shall be placed in Pending Review.
- Pending Review transactions shall not affect account balances until confirmed.

**Categorization confidence:**
- If the category is reliable, the system shall assign it automatically.
- If the category is uncertain, the transaction may still be recorded when its critical fields are reliable, but it shall remain uncategorized or be flagged for category review.

The confidence threshold shall be determined through implementation and testing. It shall not be assumed to be a fixed value before technical validation.

## 4.6 Duplicate Detection

The system shall check relevant transaction attributes before recording a detected transaction.

Potential matching attributes include:

- Account or transaction source.
- Amount.
- Transaction date and time.
- Transaction direction.
- Transaction reference or description, when available.

The exact matching logic shall be specified during technical design.

---

# 5. Non-Functional Requirements

## 5.1 Security

| ID | Requirement |
|---|---|
| NFR-001 | The system shall authenticate users before allowing access to their personal financial data. |
| NFR-002 | The system shall protect sensitive user data during transmission using secure communication protocols. |
| NFR-003 | The system shall securely store authentication credentials and integration tokens. |
| NFR-004 | The system shall request only permissions required for its functionality. |
| NFR-005 | The system shall not collect unrelated notification or email content intentionally. |

## 5.2 Privacy

| ID | Requirement |
|---|---|
| NFR-006 | The system shall clearly explain why notification and email access are required. |
| NFR-007 | The system shall allow users to disconnect supported email integrations. |
| NFR-008 | The system shall provide users with control over connected financial data sources. |
| NFR-009 | The system shall minimize the amount of sensitive information transmitted to external services. |

## 5.3 Performance

| ID | Requirement |
|---|---|
| NFR-010 | The application shall provide responsive interactions for common user actions. |
| NFR-011 | The application shall process supported transaction inputs without unnecessary delays. |
| NFR-012 | Dashboard calculations shall remain usable as transaction records increase. |

Specific performance targets shall be established after technical testing.

## 5.4 Reliability and Data Integrity

| ID | Requirement |
|---|---|
| NFR-013 | The system shall prevent invalid transaction data from being applied to account balances. |
| NFR-014 | The system shall preserve transaction consistency when editing or deleting operational transactions. |
| NFR-015 | The system shall prevent duplicate processing where duplicate detection can identify a match. |
| NFR-016 | The system shall handle unavailable external services without corrupting existing financial records. |
| NFR-017 | The system shall provide manual transaction entry as a fallback when automatic collection is unavailable. |

## 5.5 Usability

| ID | Requirement |
|---|---|
| NFR-018 | The application shall provide clear navigation for account, transaction, budget, and dashboard features. |
| NFR-019 | The application shall provide understandable feedback for invalid input and failed operations. |
| NFR-020 | The application shall clearly distinguish pending transactions from confirmed operational transactions. |

---

# 6. Data Requirements

The system is expected to manage the following primary data entities.

## 6.1 User

- User ID
- Name
- Email
- Authentication information
- Profile preferences
- Created date

## 6.2 Financial Account

- Account ID
- User ID
- Account name
- Account type
- Initial balance
- Initialization date
- Current status

## 6.3 Transaction

- Transaction ID
- User ID
- Account ID
- Amount
- Transaction type
- Transaction date
- Category ID
- Description
- Input source
- Processing status
- Created date
- Updated date

## 6.4 Historical Transaction

- Historical Transaction ID
- User ID
- Imported file reference
- Amount
- Transaction type
- Transaction date
- Category
- Description

## 6.5 Budget

- Budget ID
- User ID
- Category ID
- Budget amount
- Budget period
- Created date

## 6.6 Category

- Category ID
- Category name
- Category type
- Category description

## 6.7 Integration Source

- Integration ID
- User ID
- Provider
- Integration type
- Authorization status
- Last synchronization date

The final database schema and relationships shall be defined in the Technical Design Document.

---

# 7. External Interface Requirements

## 7.1 Android Notification Access

- The system shall use Android's Notification Listener Service for supported notification collection.
- The user shall explicitly enable Notification Access through Android system settings.
- The system shall filter notifications based on supported application sources.
- Notification formats and available information may vary by provider.

## 7.2 Email Integration

- The system shall use an authorized integration method such as Gmail API with OAuth 2.0 for supported Gmail accounts.
- The system shall not request the user's email password.
- The system shall retrieve relevant transaction emails using supported filtering and parsing rules.
- Required API scopes and provider verification requirements shall be evaluated during implementation.

## 7.3 AI Integration

- The system shall communicate with an external AI service through a defined integration interface.
- The system shall send only the data necessary for the requested AI function.
- The system shall handle AI service failures without preventing basic account and transaction management.

---

# 8. Acceptance Criteria

The MVP shall be considered functionally acceptable when the following conditions are met:

1. A user can register and complete the required onboarding flow.
2. A user can create multiple financial accounts and set initial balances.
3. A user can manually record income, expenses, and internal transfers.
4. Account balances are calculated correctly based on operational transactions.
5. Supported notifications can be detected and processed after the user grants Notification Access.
6. Supported transaction emails can be retrieved through an authorized email integration.
7. Uncertain detected transactions are placed in Pending Review and do not affect balances before confirmation.
8. Reliable detected transactions can be recorded automatically without requiring manual confirmation.
9. Potential duplicate transactions are checked before operational recording.
10. Users can import supported historical transaction files.
11. Historical transactions do not affect account balances or operational income and expense totals.
12. Supported operational transactions can be categorized automatically.
13. Users can create budgets and view budget utilization.
14. The dashboard displays account balances, income, expenses, and category summaries.
15. The system can generate basic AI-powered financial insights from available data.
16. Core manual finance-management functionality remains usable when external integrations are unavailable.

---

# 9. Requirements and Technical Constraints

The following items require technical validation before implementation commitments are finalized:

- Minimum supported Android version.
- Supported bank and e-wallet notification sources.
- Supported email providers and authorization scopes.
- Supported historical import file formats.
- Transaction parsing rules for each supported source.
- Duplicate detection logic.
- Confidence thresholds for automatic transaction processing.
- Backend and database architecture.
- AI service selection, usage limits, and cost constraints.

These constraints shall be refined in the Technical Design Document and during implementation testing.

---

# 10. Out of Scope for MVP

The following capabilities are excluded from the initial MVP unless implementation time and technical feasibility allow otherwise:

- OCR receipt scanning.
- Broad bank and e-wallet integrations.
- Voice-based transaction input.
- Investment portfolio monitoring.
- Advanced financial analytics.
- Conversational AI chatbot.
- Advanced interface customization.
- Advanced financial planning.
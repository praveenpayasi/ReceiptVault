# 4. Money is an integer amount of minor units

## Context

Floating point cannot represent most decimal amounts exactly, and expense apps are where
"₹0.30 off" bugs become visible.

## Decision

- `Money` stores `Long` minor units (paise, cents) plus a `Currency`; arithmetic is
  overflow-checked and refuses to mix currencies.
- `MoneyParser` reads what people type ("1,23,456.50", "1.234,50", "₹ 99", "12,5") without
  going through `Double`, and rejects grouping that looks like a typo ("1,234,56").
- `MoneyFormatter` is locale independent: Indian lakh/crore grouping for INR, Western grouping
  for the others, so every platform and the server print the same string.
- Category percentages use the largest-remainder method, so a legend always adds up to 100%.

## Consequences

- Totals are exact; foreign-currency expenses are shown as separate totals instead of being
  converted with a rate the offline app cannot know.

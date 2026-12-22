# Schema history

Flyway owns this schema. `V1` creates temples, accounts, role assignments, OTP challenges and refresh sessions.
`V2` creates counters, items, orders and order lines. `V3` adds stock per item and collection date and counts existing orders. Sample data for the local profile lives in `../local`.
Add subsequent changes in new versioned files and leave applied scripts unchanged.

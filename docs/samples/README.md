# Sample logs

Synthetic logs in the format of `docs/SPEC.md` §8, for developing and testing `tools/analysis`
before real phone logs exist. Not real measurements.

`run_0001/`: 3 phones (roster 1, 2, 3), 3 DATA messages each, `k = 1`.

Known facts to assert in tests:

- Expected pairs: 9 messages × 2 receivers = 18. Delivered: 17 (phone 3 never receives
  `originId=1, seq=2`). Delivery = 94.44 %.
- Phone 3 has `meta.clockOffsetMs=null`, so latencies involving phone 3 are "unknown".
- Every message is relayed exactly once and suppressed once (`heard=2`, `k=1`), except
  `originId=1, seq=2`, which only phone 2 received and relayed.

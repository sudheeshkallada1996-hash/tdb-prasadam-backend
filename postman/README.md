# Postman collection

Files:

- `prasadam.postman_collection.json`: 65 requests in 9 folders, with tests.
- `local.postman_environment.json`: the "Local" environment (everything through the gateway on 8080, sample temple 1).

## Import and run

1. Start the stack: `./start-local.sh`. This loads the sample temple Sabarimala, counters PAMBA and SANNIDHANAM, and items Aravana (Rs 100) and Appam (Rs 50).
2. In Postman, import both files and select the **Local** environment.
3. Run **Sign in (run first)** and then the folders in order, top to bottom. The Orders folder depends on the requests before it. Folder 7 checks what each role may do.
4. Folder 6 (Gateway) needs the gateway running. For the rate-limit check, run that request 40 times with the Collection Runner.

## Rate limit

The gateway allows 10 requests per second per IP, with bursts of 20. A full run sends faster than that, so set the Collection Runner's **Delay** to 200 ms. For the rate-limit check in folder 6, set the delay to 0 and run only that request 40 times.

## Running again

Some requests create data, so a second run on the same database will fail on purpose:

- "Aravana available is 500" and the stock checks assume tomorrow has no earlier orders.

For a clean run, reset the local database (`docker compose down -v`, then `./start-local.sh`).

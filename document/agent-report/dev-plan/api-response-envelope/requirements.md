# Root Requirements

## Authority and status

This is an implementation proposal derived from the user-provided request text, not an approved amendment. Existing approved contract [04-api-contract.md](../../../approved-application-docs/system-design/04-api-contract.md) currently specifies direct success DTOs and the existing `{code,message,requestId,fieldErrors}` error shape. The two contracts conflict. Owner decision API-ENV-01 is required before this proposal can replace or amend approved API requirements.

## Proposed JSON contract

Every in-scope response has `statusCode`, `error`, `message`, and `data`, including explicit nulls. `statusCode` equals actual HTTP status. Success example: `{"statusCode":200,"error":null,"message":"Thành công","data":{"id":42}}`. Failure example: `{"statusCode":409,"error":{"code":"STALE_INPUT","requestId":"req-123","fieldErrors":{},"details":{}},"message":"Dữ liệu đã thay đổi","data":null}`. Preserve inner `data` shape and error code/requestId/fieldErrors/details values.

## Proposed boundaries

Apply automatically to REST JSON under `/api/v1/**`, without per-endpoint opt-in. Preserve HTTP status and existing headers. Do not create a body for statuses/methods that prohibit one. Preserve HEAD, 204/205/304, redirects, attachments, SSE/text, Actuator, and OpenAPI behavior. Resolve `+json` and alternate JSON converters without accidentally wrapping strings or non-JSON payloads.

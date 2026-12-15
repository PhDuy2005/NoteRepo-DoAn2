# Detail Design

## Backend proposal

Use a `RestResponse<T>` DTO with explicit null serialization. Wrap successful JSON centrally with `ResponseBodyAdvice`; do not wrap an already enveloped response. Map `ApiError` through one shared mapper for `GlobalExceptionHandler` and `SecurityErrorWriter`. Review security/filter errors, CORS rejection, and `/error` fallback using the original request URI. Retain status, `X-Input-Version`, `Location`, `Cache-Control`, and security headers. Advice handles success only; error producers directly emit the common envelope.

## Frontend proposal

Use one envelope reader from `apiRequest()` and services that consume raw `Response` from `apiResponse()` (including Tasks). Feed only `data` to existing DTO parsers; map envelope `error` and `message` into `HttpClientError`; preserve version headers; handle 204 before JSON parsing. Do not use shape-based “has data, unwrap” fallback.

## Compatibility

Retain the inner pagination/data shape and existing domain DTO parsers. Confirm errors emitted outside MVC and response converters before declaring global coverage. Keep approved contract conflict visible until owner decision.

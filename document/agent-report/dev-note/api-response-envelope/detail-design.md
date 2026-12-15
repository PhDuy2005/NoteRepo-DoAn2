# Implementation Detail

Observed implementation files in the shared checkout:

- BE: `common/dto/RestResponse.java`, `common/web/FormatRestResponse.java`, `common/error/GlobalExceptionHandler.java`, `common/error/SecurityErrorWriter.java`.
- FE: `FE/src/services/httpClient.ts`, `tasksApi.ts`, `coursesApi.ts`, `availabilityApi.ts`.

Implementation review and complete endpoint/converter coverage are not established by this note. Coordinator must reconcile all agent changes and independently review the final diff.

# Evidence

## User-provided proposal

The pasted request specifies the four-field envelope, global `/api/v1/**` application, central success advice, shared error mapping, FE common parsing, and the required HTTP/security/header cases. It is proposal input, not approval to amend approved application documentation.

## Repository baseline

- Approved contract: `document/approved-application-docs/system-design/04-api-contract.md` states direct DTO success and existing error envelope; this conflicts with the proposal.
- BE baseline: `BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/common/error/ApiError.java`, `GlobalExceptionHandler.java`, and `SecurityErrorWriter.java` define current error pathways.
- FE baseline: `FE/src/services/httpClient.ts` provides `apiRequest()` and raw `apiResponse()`; `tasksApi.ts`, `coursesApi.ts`, and `availabilityApi.ts` consume raw responses.
- Implementation underway evidence observed in shared checkout: `BE/EduMate/EduMate/src/main/java/com/uit/se/doan2/edumate/common/dto/RestResponse.java`, `common/web/FormatRestResponse.java`, and edits to `GlobalExceptionHandler.java`/`SecurityErrorWriter.java`. This is not verification or owner approval.

No tests were run while preparing this plan.

---
name: edumate-date-time-picker
description: Design or change date and time controls in EduMate Vue screens using the compact interaction patterns already established in Availability.
---

# EduMate date and time controls

Before changing a date or time control, inspect the matching interaction in Availability (`AvailabilityFormDrawer.vue`, `AvailabilityView.vue`, and `BaseTextField.vue`) and reuse `BaseTextField` where its value contract fits.

- Keep date and date-time entry to one visible picker control. Do not render a native date/datetime input beside a second calendar button or picker; that duplicates controls and adds clicks.
- For date-time fields, use one combined picker that exposes the date and 24-hour time together. After the user selects a date, take them directly to time selection, then apply after the time is chosen; avoid an extra confirmation step between these stages.
- For time-only fields, preserve Availability's compact 24-hour control, immediate selection and support for the `24:00` end-of-day boundary where applicable.
- Preserve the field's existing model format, timezone interpretation, validation, labels, keyboard access and disabled/error states. Display formatting may be localized, but emitted values must retain the contract expected by the caller.
- Check the rendered UI at the actual task screen and a narrow viewport when visual testing is requested. Review for duplicate calendar affordances and unnecessary steps before finishing.

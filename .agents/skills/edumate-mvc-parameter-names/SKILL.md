---
name: edumate-mvc-parameter-names
description: Apply and review explicit Spring MVC parameter names in EduMate controllers, especially when adding or changing request mappings.
---

# EduMate MVC parameter names

When adding or changing EduMate controller method parameters, declare request parameter names in annotations explicitly. Do not rely on Java reflection metadata or the compiler's `-parameters` option for endpoint binding.

- Use `@PathVariable(name = "id")` (or the equivalent explicit `value`) for every path variable.
- Use `@RequestParam(name = "page", ...)` for every request parameter, including optional parameters and parameters with defaults.
- Preserve the public HTTP parameter spelling and existing defaults/required behavior.
- When reviewing a controller, inspect every handler method, not just the endpoint that triggered the change. Confirm all `@PathVariable` and `@RequestParam` declarations identify their names explicitly.
- Add or update focused MVC/API coverage for affected routes when the task calls for tests. Report checks actually run; do not infer runtime success from compilation alone.

Example:

```java
@GetMapping("/{id}")
TaskView get(@PathVariable(name = "id") long id,
             @RequestParam(name = "archived", defaultValue = "false") boolean archived) { ... }
```

package com.uit.se.doan2.edumate.course.service;

/**
 * Supplies complete archive impact for one integrated module and the given owner and course.
 * Reads must join the caller's transaction and use owner-scoped repository queries. Return empty
 * lists only after a successful complete read; throw on unavailable or indeterminate impact.
 * An integrated module must set blocked whenever its linked impact cannot safely be processed
 * by the actual archive workflow. Enabling the provider does not implement that workflow;
 * integration must deliver and verify the applicable archive policies before enabling it.
 *
 * <p>Every mutation that can change this impact must lock the same owner's StudentProfile using
 * StudentProfileRepository.findByOwnerForUpdate before changing dependencies, and increment its
 * inputVersion in the same transaction. This serializes mutations with archive confirmation and
 * invalidates earlier previews. Mutations assigning a course must also verify that it is active
 * and belongs to the owner while holding that lock. Providers must account for time-dependent
 * impact again on each read, including the read during confirmation.</p>
 */
public interface CourseArchiveDependencyProvider {
    enum Module { TASK, SESSION }

    Module module();

    /** True only when the module's complete archive workflow is implemented. */
    default boolean supportsIntegratedArchive() {
        return true;
    }

    CourseArchiveImpactReader.Dependencies read(long ownerId, long courseId);
}

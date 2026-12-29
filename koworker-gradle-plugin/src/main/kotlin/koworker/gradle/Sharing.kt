/**
 * Copyright (C) 2026 Maanrifa Bacar Ali
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */
package koworker.gradle

import org.gradle.api.Action
import org.gradle.api.GradleException
import org.gradle.api.Project
import org.gradle.api.Task
import org.gradle.api.artifacts.ArtifactView
import org.gradle.api.artifacts.Configuration
import org.gradle.api.artifacts.component.ComponentIdentifier
import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.component.ProjectComponentIdentifier
import org.gradle.api.attributes.Attribute
import org.gradle.api.attributes.AttributeCompatibilityRule
import org.gradle.api.attributes.AttributeContainer
import org.gradle.api.attributes.AttributeDisambiguationRule
import org.gradle.api.attributes.Category
import org.gradle.api.attributes.CompatibilityCheckDetails
import org.gradle.api.attributes.MultipleCandidatesDetails
import org.gradle.api.file.FileCollection
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.Sync
import org.gradle.api.tasks.bundling.Zip
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.targets.js.dsl.KotlinJsBinaryMode
import org.jetbrains.kotlin.gradle.targets.js.ir.KotlinJsIrCompilation
import org.jetbrains.kotlin.gradle.targets.js.ir.KotlinJsIrTarget

private const val WORKER_CATEGORY = "web-worker"

private val ModeAttribute = Attribute.of("io.github.manriif.koworker.mode", String::class.java)

// The package of the values of the module that ships a variant of workers. It chooses no variant:
// a module that takes the workers reads it.
private val PackageAttribute =
    Attribute.of("io.github.manriif.koworker.package", String::class.java)

/**
 * Teaches this project how the mode of a variant of workers is chosen.
 */
internal fun Project.registerModes() {
    dependencies.attributesSchema.attribute(ModeAttribute) { strategy ->
        strategy.compatibilityRules.add(ModeCompatibility::class.java)
        strategy.disambiguationRules.add(ModeDisambiguation::class.java)
    }
}

/**
 * Offers the [workers] of this target to the modules that depend on this one, as one archive per
 * mode. The production one is published with the library.
 */
internal fun KotlinJsIrTarget.share(
    kotlin: KotlinMultiplatformExtension,
    extension: KoworkerExtension,
    workers: Map<KotlinJsBinaryMode, FileCollection>
) {
    workers.forEach { [mode, folders] ->
        val name = "$targetName${mode.folder.capitalized()}Workers"

        // What follows the version in the name of the archive that a library publishes
        val classifier = when (mode) {
            PRODUCTION -> "$targetName-workers"
            DEVELOPMENT -> "$targetName-development-workers"
        }

        val archive = project.tasks.register("${name}Zip", Zip::class.java) { task ->
            task.group = TASK_GROUP
            task.description = "Packs the ${mode.folder} workers of $targetName for other modules."
            task.from(folders)
            task.destinationDirectory.set(directory(mode, "archives"))
            task.archiveClassifier.set(classifier)
        }

        @Suppress("UnstableApiUsage")
        val elements = project.configurations.consumable("${name}Elements") { configuration ->
            // The attributes of the runtime variant of the target, so that the same consumers
            // match, with a category of its own
            val runtime = project.configurations.getByName(runtimeElementsConfigurationName)

            configuration.attributes { attributes ->
                runtime.attributes.keySet().forEach { attributes.copy(runtime.attributes, it) }
                attributes.attribute(Category.CATEGORY_ATTRIBUTE, project.workerCategory())
                attributes.attribute(ModeAttribute, mode.folder)

                // A module that names no package fails when it generates its values, and tells
                // what to add. Without a value here, the module that takes the workers would
                // fail first, on a provider that Gradle 9.9.4 wants present.
                attributes.attributeProvider(PackageAttribute, extension.packageName.orElse(""))
            }

            configuration.outgoing.artifact(archive)
        }

        if (mode == PRODUCTION) {
            @OptIn(ExperimentalKotlinGradlePluginApi::class)
            val component = kotlin.publishing.adhocSoftwareComponent
            component.addVariantsFromConfiguration(elements.get()) { }
        }
    }
}

/**
 * The workers of the modules that [compilation] runs with, in the [mode] asked for, unpacked in
 * the folder named [folder]. A module without workers gives nothing. One that ships a worker at
 * one of the addresses of [own] fails the build, and so does one that generates its values in
 * [ownPackage], or in the package of another module.
 */
internal fun KotlinJsIrTarget.dependencyWorkers(
    compilation: KotlinJsIrCompilation,
    mode: KotlinJsBinaryMode,
    folder: String,
    own: Provider<Set<String>>,
    ownPackage: Provider<String>
): FileCollection {
    val name = "$targetName${mode.folder.capitalized()}${folder.capitalized()}Workers"
    val classpath = checkNotNull(compilation.runtimeDependencyConfigurationName)
    val services = project.objects.newInstance(Services::class.java)
    val view = project.configurations.named(classpath).map { workersOf(it, mode) }
    val archives = view.map { it.files }

    // The package of each module that ships workers, by the name of the module
    val packages = view.flatMap { it.artifacts.resolvedArtifacts }.map { artifacts ->
        artifacts.mapNotNull { artifact ->
            val packageName = artifact.variant.attributes.getAttribute(PackageAttribute)
            packageName?.let { artifact.id.componentIdentifier.displayName to it }
        }.toMap()
    }

    val task = project.tasks.register(name, Sync::class.java) { task ->
        task.group = TASK_GROUP
        task.description = "Unpacks the ${mode.folder} workers that $targetName depends on."
        task.inputs.files(archives)
        task.from(archives.map { files -> files.map { services.archives.zipTree(it) } })
        task.into(directory(mode, folder))

        // Two modules that serve a worker at the same address would overwrite each other
        task.duplicatesStrategy = FAIL

        task.inputs.property("ownWorkers", own)
        task.inputs.property("ownPackage", ownPackage).optional(true)
        task.inputs.property("packages", packages)
        task.doFirst(RefusePackages(ownPackage, packages))
        task.doLast(RefuseAddresses(own))
    }

    // The link of a program whose modules share a package fails in the compiler (Kotlin 2.5.0),
    // so the task that names these modules runs first
    compilation.binaries.matching { it.mode == mode }.configureEach { binary ->
        binary.linkTask.configure { it.mustRunAfter(task) }
    }

    return project.files(task)
}

// Each module of the classpath is asked for its variant of workers instead of its library, and
// the ones that have none are left out
private fun KotlinJsIrTarget.workersOf(
    configuration: Configuration,
    mode: KotlinJsBinaryMode
): ArtifactView = configuration.incoming.artifactView { view ->
    @Suppress("UnstableApiUsage")
    view.withVariantReselection()
    view.lenient(true)

    // The classes of the module itself are on the classpath of its tests as files, which have
    // no variant to choose from
    view.componentFilter { it.hasVariants() }

    // A view that chooses again asks for its own attributes alone, so it repeats those of the
    // classpath, which tell the target
    view.attributes { attributes ->
        val requested = configuration.attributes

        requested.keySet().forEach { attributes.copy(requested, it) }
        attributes.attribute(Category.CATEGORY_ATTRIBUTE, project.workerCategory())
        attributes.attribute(ModeAttribute, mode.folder)
    }
}

private fun ComponentIdentifier.hasVariants(): Boolean =
    this is ProjectComponentIdentifier || this is ModuleComponentIdentifier

private fun Project.workerCategory(): Category =
    objects.named(Category::class.java, WORKER_CATEGORY)

private fun <T : Any> AttributeContainer.copy(
    source: AttributeContainer,
    key: Attribute<T>
) {
    source.getAttribute(key)?.let { attribute(key, it) }
}

// Two modules that generate WorkerScripts in one package give a program two objects of one name.
// It links a single one, and the values of the other module fail when they are read.
private class RefusePackages(
    private val own: Provider<String>,
    private val modules: Provider<Map<String, String>>
) : Action<Task> {

    override fun execute(task: Task) {
        val ours = listOfNotNull(own.orNull?.let { "this module" to it })
        val packages = (modules.get().toList() + ours).groupBy({ it.second }, { it.first })

        packages.entries.firstOrNull { it.value.size > 1 }?.let { [packageName, users] ->
            throw GradleException(
                "The values of the workers of ${users.joinToString(" and ")} are generated in " +
                    "one package, $packageName. Each module names a package of its own."
            )
        }
    }
}

// A worker of the module would mix its files with the ones of a dependency at the same address
private class RefuseAddresses(private val own: Provider<Set<String>>) : Action<Task> {

    override fun execute(task: Task) {
        val unpacked = task.outputs.files.singleFile
        val taken = own.get().filter { unpacked.resolve(it).isFile }

        if (taken.isNotEmpty()) {
            throw GradleException(
                "A module on the classpath ships a worker at an address of this module: " +
                    "${taken.joinToString()}. An address serves one worker in an application."
            )
        }
    }
}

// A published library ships its production workers alone, so they also answer a request for the
// development ones
internal abstract class ModeCompatibility : AttributeCompatibilityRule<String> {

    override fun execute(details: CompatibilityCheckDetails<String>) {
        if (details.producerValue == KotlinJsBinaryMode.PRODUCTION.folder) {
            details.compatible()
        }
    }
}

// A module of the build offers both modes: the one asked for wins
internal abstract class ModeDisambiguation : AttributeDisambiguationRule<String> {

    override fun execute(details: MultipleCandidatesDetails<String>) {
        val wanted = details.consumerValue

        if (wanted != null && wanted in details.candidateValues) {
            details.closestMatch(wanted)
        }
    }
}

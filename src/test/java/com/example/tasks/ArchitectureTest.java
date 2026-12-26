package com.example.tasks;

import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.DisplayName;

@AnalyzeClasses(packages = "com.example.tasks", importOptions = ImportOption.DoNotIncludeTests.class)
@DisplayName("The one where package dependencies stay cycle-free")
class ArchitectureTest {

	@ArchTest
	static final ArchRule no_package_cycles = slices().matching("com.example.tasks.(*)..").should().beFreeOfCycles()
			.allowEmptyShould(true);

}

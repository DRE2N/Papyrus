package de.erethon.papyrus.world;

import org.junit.platform.suite.api.ConfigurationParameter;
import org.junit.platform.suite.api.SelectClasses;
import org.junit.platform.suite.api.Suite;

@Suite
@SelectClasses(ImposterSectionsTest.class)
@ConfigurationParameter(key = "TestSuite", value = "VanillaFeature")
class ImposterTestSuite {}

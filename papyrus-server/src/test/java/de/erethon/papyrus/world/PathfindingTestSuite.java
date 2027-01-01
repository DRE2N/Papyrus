package de.erethon.papyrus.world;

import net.minecraft.world.level.pathfinder.PendingAsyncPathTest;
import org.junit.platform.suite.api.ConfigurationParameter;
import org.junit.platform.suite.api.SelectClasses;
import org.junit.platform.suite.api.Suite;

@Suite
@SelectClasses({AsyncPathEqualityTest.class, PendingAsyncPathTest.class})
@ConfigurationParameter(key = "TestSuite", value = "VanillaFeature")
class PathfindingTestSuite {}

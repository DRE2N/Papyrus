package de.erethon.papyrus.command;

import org.junit.platform.suite.api.ConfigurationParameter;
import org.junit.platform.suite.api.SelectClasses;
import org.junit.platform.suite.api.Suite;

@Suite
@SelectClasses(RawBrigadierCommandsPacketTest.class)
@ConfigurationParameter(key = "TestSuite", value = "AllFeatures")
class CommandTestSuite {}

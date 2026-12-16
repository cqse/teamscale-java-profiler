package com.teamscale.client

import com.teamscale.test.commons.SystemTestUtils
import com.teamscale.test.commons.SystemTestUtils.dumpCoverage
import com.teamscale.test.commons.TeamscaleMockServer
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import systemundertest.SystemUnderTest
import java.nio.file.Paths
import kotlin.io.path.readLines

/**
 * Runs the agent with an interval of one minute against our [TeamscaleMockServer]. Forces a dump that the server
 * rejects, then one that it accepts. Checks that the agent warns about the short interval and raises it only after
 * the accepted upload.
 */
class DumpIntervalTooShortSystemTest {
	@Test
	fun appliesShortIntervalUntilFirstSuccessfulUpload() {
		System.setProperty("org.eclipse.jetty.util.log.class", "org.eclipse.jetty.util.log.StdErrLog")
		System.setProperty("org.eclipse.jetty.LEVEL", "OFF")
		val teamscaleMockServer = TeamscaleMockServer(SystemTestUtils.TEAMSCALE_PORT)
			.withAuthentication("other-user", "other-token")
			.acceptingReportUploads()

		SystemUnderTest().foo()
		dumpCoverage(SystemTestUtils.AGENT_PORT)

		assertThat(LOG_FILE.readLines())
			.`as`("An upload that the server rejected should keep the short interval")
			.noneMatch { it.contains(INCREASE_MESSAGE) }

		teamscaleMockServer.withAuthentication("fake", "fake")
		SystemUnderTest().foo()
		dumpCoverage(SystemTestUtils.AGENT_PORT)

		val log = LOG_FILE.readLines()
		assertThat(log.filter { it.contains("You configured an interval smaller than 1h.") })
			.`as`("An agent that uploads with a short interval should warn once at startup")
			.hasSize(1)
			.allMatch { it.contains("WARN") }
		assertThat(log)
			.`as`("The first successful upload should raise the interval to one hour")
			.anyMatch { it.contains("INFO") && it.contains(INCREASE_MESSAGE) }
	}

	companion object {
		private val LOG_FILE = Paths.get("logTest").resolve("logs").resolve("teamscale-jacoco-agent.log")

		private const val INCREASE_MESSAGE = "Increased the coverage dump interval from 1 to 60 minutes."
	}
}

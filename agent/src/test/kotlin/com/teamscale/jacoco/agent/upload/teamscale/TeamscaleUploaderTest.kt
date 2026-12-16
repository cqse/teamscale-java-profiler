package com.teamscale.jacoco.agent.upload.teamscale

import com.teamscale.client.CommitDescriptor.Companion.parse
import com.teamscale.client.EReportFormat
import com.teamscale.client.TeamscaleServer
import com.teamscale.jacoco.agent.upload.UploadTestBase
import okhttp3.mockwebserver.MockResponse
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class TeamscaleUploaderTest : UploadTestBase() {
	@BeforeEach
	fun setUpTeamscaleUploader() {
		val server = TeamscaleServer()
		server.url = mockWebServer!!.url(serverUrl)
		server.project = "project"
		server.partition = "partition"
		server.commit = parse("master:HEAD")
		server.userName = "user"
		server.userAccessToken = "token"
		uploader = TeamscaleUploader(server, EReportFormat.JACOCO)
	}

	@ParameterizedTest
	@CsvSource("200, true", "400, false")
	fun reportsWhetherTeamscaleAcceptedUpload(responseCode: Int, isAccepted: Boolean) {
		mockWebServer!!.enqueue(MockResponse().setResponseCode(responseCode))

		assertThat(uploader!!.upload(coverageFile!!))
			.`as`("Only an upload that Teamscale accepted should count as an upload")
			.isEqualTo(isAccepted)
	}
}

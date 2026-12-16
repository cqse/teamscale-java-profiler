package com.teamscale.jacoco.agent

import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.slf4j.Logger
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

class IntervalDumperTest {
	private val logger = mock<Logger>()

	private val scheduler = FakeScheduler()

	@Test
	fun schedulesDumpsAtConfiguredShortInterval() {
		var dumpCount = 0
		startedDumper { dumpCount++ }

		scheduler.activeSchedules.single().action()

		assertThat(scheduler.activeSchedules.map { it.period })
			.`as`("An agent that has not uploaded yet should dump at its short interval")
			.containsExactly(1.minutes)
		assertThat(dumpCount).`as`("Each scheduled run should dump").isEqualTo(1)
	}

	@Test
	fun warnsAtStartAboutShortUploadInterval() {
		startedDumper()

		verify(logger).warn(SHORT_INTERVAL_WARNING)
	}

	@Test
	fun logsLongIntervalAtStartWithoutWarning() {
		startedDumper(intervalInMinutes = 480)

		verify(logger).info("Dumping every 480 minutes.")
		verify(logger, never()).warn(any<String>())
	}

	@Test
	fun reschedulesEveryHourAfterFirstSuccessfulUpload() {
		val dumper = startedDumper()

		dumper.recordSuccessfulUpload()

		assertThat(scheduler.activeSchedules.map { it.period })
			.`as`("The first successful upload should replace the short schedule by an hourly one")
			.containsExactly(60.minutes)
		verify(logger).info(INCREASE_MESSAGE)
	}

	@Test
	fun warnsThatTeamscaleStillShowsShortIntervalAfterIncrease() {
		val dumper = startedDumper(profilerConfigurationId = "my-config")

		dumper.recordSuccessfulUpload()

		verify(logger).warn(
			"$INCREASE_MESSAGE The profiler configuration my-config in Teamscale still sets interval=1." +
					" Set it to 60 or more there so that Teamscale shows the interval the agent uses."
		)
		verify(logger, never()).info(INCREASE_MESSAGE)
	}

	@Test
	fun keepsHourlyScheduleAfterLaterUploads() {
		val dumper = startedDumper()

		dumper.recordSuccessfulUpload()
		dumper.recordSuccessfulUpload()

		assertThat(scheduler.schedules)
			.`as`("A later successful upload should not schedule again")
			.hasSize(2)
	}

	@Test
	fun keepsScheduleOfAgentThatOnlyWritesToLocalDisk() {
		val dumper = startedDumper(isUploading = false)

		dumper.recordSuccessfulUpload()

		assertThat(scheduler.activeSchedules.map { it.period })
			.`as`("An agent that only writes to the local disk should keep dumping every minute")
			.containsExactly(1.minutes)
		verify(logger, never()).warn(any<String>())
	}

	@Test
	fun neitherReschedulesNorLogsIncreaseAfterStop() {
		val dumper = startedDumper()

		dumper.stop()
		dumper.recordSuccessfulUpload()

		assertThat(scheduler.isShutDown).`as`("Stopping should shut the scheduler down").isTrue()
		assertThat(scheduler.schedules)
			.`as`("An upload by the dump at shutdown should not schedule again")
			.hasSize(1)
		verify(logger, never()).info(INCREASE_MESSAGE)
	}

	/** Creates a dumper on [scheduler] that logs to [logger], and starts it. */
	private fun startedDumper(
		intervalInMinutes: Int = 1,
		isUploading: Boolean = true,
		profilerConfigurationId: String? = null,
		dump: () -> Unit = {}
	) = IntervalDumper(intervalInMinutes, isUploading, profilerConfigurationId, logger, scheduler, dump).apply { start() }

	private class FakeScheduler : PeriodicScheduler {
		/** Every schedule made, in order, the cancelled ones included. */
		val schedules = mutableListOf<Schedule>()

		/** Whether [shutdown] was called. */
		var isShutDown = false
			private set

		/** The schedules that nobody cancelled. */
		val activeSchedules
			get() = schedules.filterNot { it.isCancelled }

		override fun schedule(period: Duration, action: () -> Unit): () -> Unit {
			val schedule = Schedule(period, action)
			schedules += schedule
			return { schedule.isCancelled = true }
		}

		override fun shutdown() {
			isShutDown = true
		}

		/**
		 * One call of [FakeScheduler.schedule].
		 *
		 * @property period The time between two runs of [action].
		 * @property action The action the call scheduled.
		 */
		class Schedule(val period: Duration, val action: () -> Unit) {
			/** Whether the function that [FakeScheduler.schedule] returned was called. */
			var isCancelled = false
		}
	}

	private companion object {
		const val SHORT_INTERVAL_WARNING = "You configured an interval smaller than 1h. This causes excessive amounts" +
				" of data to be sent to the server. This interval applies until the first successful upload, then the" +
				" interval increases to 1h."

		const val INCREASE_MESSAGE = "Increased the coverage dump interval from 1 to 60 minutes."
	}
}

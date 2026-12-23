package dev.websign.sillbeam

import com.google.gson.Gson
import com.google.gson.annotations.SerializedName

data class DoctorCheck(val id: String, val status: String, val description: String, val detail: String)
data class DoctorError(val code: String, val message: String)
data class DoctorReport(
    @SerializedName("schema_version") val schemaVersion: Long,
    val status: String,
    @SerializedName("exit_code") val exitCode: Int,
    val summary: Map<String, Long>, val checks: List<DoctorCheck>, val errors: List<DoctorError>,
)
object DoctorParser {
    private val statuses = listOf("verified", "action required", "not verified")

    fun parse(text: String, exit: Int): DoctorReport {
        val json = CoreSchema.read(text, "doctor-report.schema.json", "Doctor", exit)
        val report = Gson().fromJson(json, DoctorReport::class.java)
        val counts = report.checks.groupingBy { it.status }.eachCount()
        require(report.summary == statuses.associateWith { counts.getOrDefault(it, 0).toLong() }) {
            "Doctor summary counts do not match the checks"
        }
        require(report.checks.isNotEmpty() || report.errors.isNotEmpty()) { "Doctor report contains no checks or command errors" }
        val expected = when {
            report.errors.isNotEmpty() || "not verified" in counts -> 2
            "action required" in counts -> 1
            else -> 0
        }
        require(exit == expected && report.exitCode == expected && report.status == statuses[expected]) {
            "Doctor checks, status and exit codes disagree"
        }
        return report
    }
}

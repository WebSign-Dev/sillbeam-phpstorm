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
    fun parse(text: String, exit: Int): DoctorReport {
        val json = CoreSchema.read(text, "doctor-report.schema.json", "Doctor", exit)
        val report = Gson().fromJson(json, DoctorReport::class.java)
        require(exit == report.exitCode) { "Doctor exit code mismatch" }
        return report
    }
}

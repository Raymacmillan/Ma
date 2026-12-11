package dev.ma.app.path

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.safety by preferencesDataStore(name = "ma_safety")

data class Contact(val name: String, val number: String)

/**
 * A plan written on a calm day, for a dark one. Its shape follows the structure crisis
 * clinicians use: notice the signs, try what helps on your own, change the scene,
 * reach people, make the space safer, and remember why. All in the person's own words.
 */
data class SafetyPlan(
    val signs: String = "",
    val alone: String = "",
    val distract: String = "",
    val safer: String = "",
    val reasons: String = "",
    val people: List<Contact> = emptyList(),
) {
    val isEmpty get() = signs.isBlank() && alone.isBlank() && distract.isBlank() &&
        safer.isBlank() && reasons.isBlank() && people.isEmpty()
}

enum class PlanPart(val title: String, val prompt: String) {
    SIGNS("When it starts", "Thoughts, moods or situations that tell me a hard moment is coming."),
    ALONE("What I can do alone", "Things that settle me without anyone else: a walk, a shower, music, a game of chess."),
    DISTRACT("Where I can go", "Places and people that take my mind elsewhere, even without talking about it."),
    SAFER("Making my space safer", "What I will put away, or ask someone to hold for me."),
    REASONS("Why I stay", "People, plans, small things. Anything worth another day."),
}

class SafetyStore(context: Context) {
    private val ds = context.applicationContext.safety

    val flow: Flow<SafetyPlan> = ds.data.map { p ->
        SafetyPlan(
            signs = p[SIGNS].orEmpty(),
            alone = p[ALONE].orEmpty(),
            distract = p[DISTRACT].orEmpty(),
            safer = p[SAFER].orEmpty(),
            reasons = p[REASONS].orEmpty(),
            people = p[PEOPLE].orEmpty().lines().mapNotNull { line ->
                val i = line.indexOf('\t')
                if (i <= 0) null else Contact(line.substring(0, i), line.substring(i + 1))
            },
        )
    }

    suspend fun set(part: PlanPart, text: String) {
        val key = when (part) {
            PlanPart.SIGNS -> SIGNS
            PlanPart.ALONE -> ALONE
            PlanPart.DISTRACT -> DISTRACT
            PlanPart.SAFER -> SAFER
            PlanPart.REASONS -> REASONS
        }
        ds.edit { it[key] = text.trim() }
    }

    suspend fun setPeople(people: List<Contact>) {
        ds.edit { p -> p[PEOPLE] = people.joinToString("\n") { "${it.name.replace('\t', ' ')}\t${it.number}" } }
    }

    companion object {
        private val SIGNS = stringPreferencesKey("signs")
        private val ALONE = stringPreferencesKey("alone")
        private val DISTRACT = stringPreferencesKey("distract")
        private val SAFER = stringPreferencesKey("safer")
        private val REASONS = stringPreferencesKey("reasons")
        private val PEOPLE = stringPreferencesKey("people")

        fun text(plan: SafetyPlan, part: PlanPart) = when (part) {
            PlanPart.SIGNS -> plan.signs
            PlanPart.ALONE -> plan.alone
            PlanPart.DISTRACT -> plan.distract
            PlanPart.SAFER -> plan.safer
            PlanPart.REASONS -> plan.reasons
        }
    }
}

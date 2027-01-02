package us.lemesh.nodedb.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotMutableState

/**
 * Upgrade-safe saveable state. A previous install can restore a value of the wrong
 * type when composition order changes. Falling back to [initial] keeps launch alive.
 */
@Composable
fun rememberSaveableBoolean(key: String, initial: Boolean): MutableState<Boolean> {
    return rememberSaveable(key = key, saver = booleanStateSaver(initial)) {
        mutableStateOf(initial)
    }
}

@Composable
fun rememberSaveableString(key: String, initial: String): MutableState<String> {
    return rememberSaveable(key = key, saver = stringStateSaver(initial)) {
        mutableStateOf(initial)
    }
}

@Composable
fun rememberSaveableNullableString(key: String, initial: String?): MutableState<String?> {
    return rememberSaveable(key = key, saver = nullableStringStateSaver()) {
        mutableStateOf(initial)
    }
}

@Composable
fun rememberSaveableNullableInt(key: String, initial: Int?): MutableState<Int?> {
    return rememberSaveable(key = key, saver = nullableIntStateSaver()) {
        mutableStateOf(initial)
    }
}

@Composable
fun rememberSaveableInt(key: String, initial: Int): MutableState<Int> {
    return rememberSaveable(key = key, saver = intStateSaver(initial)) {
        mutableStateOf(initial)
    }
}

@Composable
fun rememberSaveableNullableLong(key: String, initial: Long?): MutableState<Long?> {
    return rememberSaveable(key = key, saver = nullableLongStateSaver()) {
        mutableStateOf(initial)
    }
}

@Composable
inline fun <reified T : Enum<T>> rememberSaveableEnum(key: String, initial: T): MutableState<T> {
    return rememberSaveable(key = key, saver = enumStateSaver(initial)) {
        mutableStateOf(initial)
    }
}

internal fun booleanStateSaver(initial: Boolean): Saver<MutableState<Boolean>, Any> = Saver(
    save = { it.value },
    restore = { restored -> mutableStateOf(restoredBoolean(restored) ?: initial) }
)

internal fun stringStateSaver(initial: String): Saver<MutableState<String>, Any> = Saver(
    save = { it.value },
    restore = { restored -> mutableStateOf(restoredString(restored) ?: initial) }
)

internal fun nullableStringStateSaver(): Saver<MutableState<String?>, Any> = Saver(
    save = { it.value ?: "" },
    restore = { restored -> mutableStateOf(restoredString(restored)?.takeIf { it.isNotEmpty() }) }
)

internal fun intStateSaver(initial: Int): Saver<MutableState<Int>, Any> = Saver(
    save = { it.value },
    restore = { restored -> mutableStateOf(restoredInt(restored) ?: initial) }
)

internal fun nullableLongStateSaver(): Saver<MutableState<Long?>, Any> = Saver(
    save = { it.value ?: Long.MIN_VALUE },
    restore = { restored ->
        val value = when (val raw = unwrapSaved(restored)) {
            is Long -> raw
            is Number -> raw.toLong()
            else -> null
        }
        mutableStateOf(value?.takeUnless { it == Long.MIN_VALUE })
    }
)

internal fun nullableIntStateSaver(): Saver<MutableState<Int?>, Any> = Saver(
    save = { it.value ?: Int.MIN_VALUE },
    restore = { restored ->
        val value = restoredInt(restored)
        mutableStateOf(value?.takeUnless { it == Int.MIN_VALUE })
    }
)

inline fun <reified T : Enum<T>> enumStateSaver(initial: T): Saver<MutableState<T>, Any> = Saver(
    save = { it.value.name },
    restore = { restored ->
        val name = restoredString(restored)
        val match = enumValues<T>().firstOrNull { it.name == name }
        mutableStateOf(match ?: initial)
    }
)

internal fun unwrapSaved(restored: Any?): Any? {
    return if (restored is SnapshotMutableState<*>) restored.value else restored
}

internal fun restoredBoolean(restored: Any?): Boolean? = unwrapSaved(restored) as? Boolean

fun restoredString(restored: Any?): String? {
    return when (val value = unwrapSaved(restored)) {
        is String -> value
        is Enum<*> -> value.name
        else -> null
    }
}

internal fun restoredInt(restored: Any?): Int? {
    return when (val value = unwrapSaved(restored)) {
        is Int -> value
        is Number -> value.toInt()
        else -> null
    }
}

package com.h4ckm310n.s5w2c

import androidx.annotation.StringRes
import java.math.BigInteger

internal enum class UpdateChannel(@StringRes val label: Int) {
    RELEASE(R.string.update_channel_release),
    PRE_RELEASE(R.string.update_channel_pre_release),
    NIGHTLY(R.string.update_channel_nightly)
}

private val versionPattern = Regex(
    """(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)(?:\.(0|[1-9][0-9]*))?(?:-([0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*))?"""
)

internal class ReleaseVersion private constructor(
    val name: String,
    private val numbers: List<BigInteger>,
    private val identifiers: List<String>
) : Comparable<ReleaseVersion> {
    val channel: UpdateChannel
        get() {
            val prefix = identifiers.firstOrNull()?.substringBefore('-')
            return when {
                prefix == null -> UpdateChannel.RELEASE
                prefix.equals("nightly", ignoreCase = true) -> UpdateChannel.NIGHTLY
                else -> UpdateChannel.PRE_RELEASE
            }
        }

    override fun compareTo(other: ReleaseVersion): Int {
        for (index in numbers.indices) {
            val order = numbers[index].compareTo(other.numbers[index])
            if (order != 0) return order
        }
        if (identifiers.isEmpty() || other.identifiers.isEmpty()) {
            return identifiers.isEmpty().compareTo(other.identifiers.isEmpty())
        }
        for (index in 0 until minOf(identifiers.size, other.identifiers.size)) {
            val left = identifiers[index]
            val right = other.identifiers[index]
            val leftNumber = left.takeIf { it.all(Char::isDigit) }?.toBigInteger()
            val rightNumber = right.takeIf { it.all(Char::isDigit) }?.toBigInteger()
            val order = when {
                leftNumber != null && rightNumber != null -> leftNumber.compareTo(rightNumber)
                leftNumber != null -> -1
                rightNumber != null -> 1
                else -> left.compareTo(right)
            }
            if (order != 0) return order
        }
        return identifiers.size.compareTo(other.identifiers.size)
    }

    companion object {
        fun parse(name: String): ReleaseVersion? {
            val match = versionPattern.matchEntire(name) ?: return null
            val numbers = (1..3).map { match.groupValues[it].ifEmpty { "0" }.toBigInteger() }
            val identifiers = match.groups[4]?.value?.split('.').orEmpty()
            return ReleaseVersion(name, numbers, identifiers)
        }

        fun fromTag(tag: String): ReleaseVersion? =
            if (tag.startsWith("v")) parse(tag.drop(1)) else null
    }
}

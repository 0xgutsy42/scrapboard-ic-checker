package com.scrapboard.icchecker.data

enum class RomGroup(val label: String) {
    /** eMCP / uMCP: storage and RAM in one package. */
    CODED("CODED"),

    /** eMMC / UFS: storage only. */
    NC("NC"),
}

/**
 * The scrap grade shown on each result.
 *
 * @param group CODED or NC, or null when the family is not one of eMMC / UFS / eMCP / uMCP.
 * @param grade "A1".."A6" for CODED, "NC16".."NC512" for NC, or null when the capacity has no grade.
 */
data class RomClass(
    val group: RomGroup?,
    val grade: String?,
    val storageGb: Int,
    /** Badge for chips outside the grading, such as RAM-only parts ("RAM 4GB"). */
    val otherLabel: String? = null,
) {
    /** Text for the result badge, e.g. "CODED A3", "NC64", or "CODED 8GB" when there is no grade. */
    val badge: String
        get() = when {
            group == null -> otherLabel ?: "UNKNOWN"
            grade == null && storageGb <= 0 -> group.label
            grade == null -> "${group.label} ${storageGb}GB"
            group == RomGroup.CODED -> "CODED $grade"
            else -> grade
        }
}

/** All grading rules live here, so a new capacity or grade is a one-line change. */
object RomClassifier {

    /** CODED grades (eMCP / uMCP) by capacity in GB. */
    val CODED_GRADES: Map<Int, String> = linkedMapOf(
        16 to "A1",
        32 to "A2",
        64 to "A3",
        128 to "A4",
        256 to "A5",
        512 to "A6",
    )

    /** NC grades (eMMC / UFS) by capacity in GB. */
    val NC_GRADES: Map<Int, String> = linkedMapOf(
        16 to "NC16",
        32 to "NC32",
        64 to "NC64",
        128 to "NC128",
        256 to "NC256",
        512 to "NC512",
    )

    fun groupOf(family: String): RomGroup? = when (family.trim().uppercase()) {
        "EMCP", "UMCP" -> RomGroup.CODED
        "EMMC", "UFS" -> RomGroup.NC
        else -> null
    }

    /** Grade for a group and size; [gradeKnown] false when the size itself is unknown. */
    fun rom(group: RomGroup?, gb: Int, gradeKnown: Boolean = true): RomClass {
        val grade = if (!gradeKnown) null else when (group) {
            RomGroup.CODED -> CODED_GRADES[gb]
            RomGroup.NC -> NC_GRADES[gb]
            null -> null
        }
        return RomClass(group, grade, if (gradeKnown) gb else 0)
    }

    fun classify(chip: IcChip): RomClass {
        if (chip.family.equals("RAM", ignoreCase = true)) {
            return RomClass(null, null, 0, otherLabel = listOfNotNull("RAM", chip.ram).joinToString(" "))
        }
        val gb = chip.storageGb
        val group = groupOf(chip.family)
        val grade = when (group) {
            RomGroup.CODED -> CODED_GRADES[gb]
            RomGroup.NC -> NC_GRADES[gb]
            null -> null
        }
        return RomClass(group, grade, gb)
    }
}

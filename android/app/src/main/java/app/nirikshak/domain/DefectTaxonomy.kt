package app.nirikshak.domain

object DefectTaxonomy {
    val classes: List<DefectClass> = DefectClass.entries

    private val labels = mapOf(
        DefectClass.SEAL_LEAK to "Seal leak",
        DefectClass.LABEL_MISPRINT to "Label misprint",
        DefectClass.EXPIRY_MISSING to "Expiry missing",
        DefectClass.UNDERFILL to "Underfill",
        DefectClass.FOREIGN_MATTER to "Foreign matter",
        DefectClass.PACK_DAMAGE to "Pack damage",
        DefectClass.OTHER to "Other",
    )

    fun label(c: DefectClass): String = labels.getValue(c)
}

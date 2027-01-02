package ru.astrainteractive.astralibs.skin.model

public sealed class SkinLookupError(message: String, cause: Throwable?) : Exception(message, cause)

public class SkinNotFoundError(message: String) : SkinLookupError(message, null)

public class SkinSourcesEmptyError : SkinLookupError("Skin source list is empty", null)

public class SkinApiIncompatibleError(cause: Throwable) :
    SkinLookupError("The skin plugin has an incompatible API", cause)

public class SkinApiDisabledError(cause: Throwable) :
    SkinLookupError("The skin plugin API is not enabled", cause)

public class SkinRequestError(cause: Throwable) :
    SkinLookupError("The skin plugin could not request the skin", cause)

public class SkinUnknownError(cause: Throwable) :
    SkinLookupError("Failed to load skin", cause)

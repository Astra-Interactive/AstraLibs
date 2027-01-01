package ru.astrainteractive.astralibs.skin.model

internal sealed class SkinLookupError(message: String, cause: Throwable) : Exception(message, cause)

internal class SkinApiIncompatibleError(cause: Throwable) :
    SkinLookupError("The skin plugin has an incompatible API", cause)

internal class SkinApiDisabledError(cause: Throwable) :
    SkinLookupError("The skin plugin API is not enabled", cause)

internal class SkinRequestError(cause: Throwable) :
    SkinLookupError("The skin plugin could not request the skin", cause)

internal class SkinUnknownError(cause: Throwable) :
    SkinLookupError("The skin plugin failed to find the skin", cause)

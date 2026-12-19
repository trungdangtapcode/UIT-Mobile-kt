val date = uri.getQueryParameter("date")
if (date != null &&
    runCatching {
        LocalDate.parse(date)
    }.isFailure
) return null

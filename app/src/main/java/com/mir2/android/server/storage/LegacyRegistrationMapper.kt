package com.mir2.android.server.storage

import com.mir2.core.protocol.legacy.LegacyRegistrationData

/** Maps the two legacy fixed registration records to the app-private account schema. */
fun LegacyRegistrationData.toAccountRegistrationFields(): AccountRegistrationFields =
    AccountRegistrationFields(
        userName = entry.userName,
        ssNo = entry.ssNo,
        phone = entry.phone,
        quiz = entry.quiz,
        answer = entry.answer,
        email = entry.email,
        quiz2 = additional.quiz2,
        answer2 = additional.answer2,
        birthday = additional.birthday,
        mobilePhone = additional.mobilePhone,
        memo = additional.memo,
        memo2 = additional.memo2
    )

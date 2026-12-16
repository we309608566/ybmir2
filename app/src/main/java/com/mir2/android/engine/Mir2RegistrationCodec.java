package com.mir2.android.engine;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Original 10th-anniversary CM_ADDNEWUSER body.
 *
 * The Delphi client sends two independently 6-bit encoded fixed-layout buffers:
 * TUserEntry (148 bytes) followed by TUserEntryAdd (143 bytes). The confirmation
 * field is UI-only and is intentionally not present on the wire.
 */
public final class Mir2RegistrationCodec {
    public static final int USER_ENTRY_SIZE = 148;
    public static final int USER_ENTRY_ADD_SIZE = 143;
    public static final int USER_ENTRY_ENCODED_SIZE = 198;
    public static final int USER_ENTRY_ADD_ENCODED_SIZE = 191;
    public static final int ENCODED_BODY_SIZE = USER_ENTRY_ENCODED_SIZE + USER_ENTRY_ADD_ENCODED_SIZE;

    private Mir2RegistrationCodec() { }

    /** Input order is the 13-field Android registration form. */
    public static byte[] encode(String[] fields) {
        if (fields == null || fields.length != 13) {
            throw new IllegalArgumentException("registration form must contain 13 fields");
        }
        byte[] user = new byte[USER_ENTRY_SIZE];
        int p = 0;
        p = put(user, p, 11, fields[0]);  // SAccount
        p = put(user, p, 11, fields[1]);  // SPassword
        p = put(user, p, 21, fields[3]);  // SUserName
        p = put(user, p, 15, fields[4]);  // SSSNo
        p = put(user, p, 15, fields[10]); // SPhone
        p = put(user, p, 21, fields[6]);  // SQuiz
        p = put(user, p, 13, fields[7]);  // SAnswer
        p = put(user, p, 41, fields[12]); // SEMail

        byte[] extra = new byte[USER_ENTRY_ADD_SIZE];
        p = 0;
        p = put(extra, p, 21, fields[8]);  // SQuiz2
        p = put(extra, p, 13, fields[9]);  // SAnswer2
        p = put(extra, p, 11, fields[5]);  // SBirthDay
        p = put(extra, p, 16, fields[11]); // SMobilePhone
        p = put(extra, p, 41, "");         // SMemo
        put(extra, p, 41, "");             // SMemo2

        byte[] encodedUser = Mir2ProtocolCodec.encode6Bit(user);
        byte[] encodedExtra = Mir2ProtocolCodec.encode6Bit(extra);
        if (encodedUser.length != USER_ENTRY_ENCODED_SIZE
                || encodedExtra.length != USER_ENTRY_ADD_ENCODED_SIZE) {
            throw new IllegalStateException("unexpected Delphi registration buffer encoding size");
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream(ENCODED_BODY_SIZE);
        output.write(encodedUser, 0, encodedUser.length);
        output.write(encodedExtra, 0, encodedExtra.length);
        return output.toByteArray();
    }

    /** Decodes both fixed buffers back into the same 13-field form. */
    public static String[] decode(byte[] encodedBody) {
        if (encodedBody == null || encodedBody.length != ENCODED_BODY_SIZE) {
            throw new IllegalArgumentException("invalid encoded registration body length");
        }
        byte[] user = Mir2ProtocolCodec.decode6Bit(
                Arrays.copyOfRange(encodedBody, 0, USER_ENTRY_ENCODED_SIZE));
        byte[] extra = Mir2ProtocolCodec.decode6Bit(
                Arrays.copyOfRange(encodedBody, USER_ENTRY_ENCODED_SIZE, ENCODED_BODY_SIZE));
        if (user.length != USER_ENTRY_SIZE || extra.length != USER_ENTRY_ADD_SIZE) {
            throw new IllegalArgumentException("invalid decoded Delphi registration buffers");
        }
        String[] fields = new String[13];
        int p = 0;
        fields[0] = get(user, p, 11); p += 11;
        fields[1] = get(user, p, 11); p += 11;
        fields[2] = fields[1]; // confirmation is validated locally, not sent
        fields[3] = get(user, p, 21); p += 21;
        fields[4] = get(user, p, 15); p += 15;
        fields[10] = get(user, p, 15); p += 15;
        fields[6] = get(user, p, 21); p += 21;
        fields[7] = get(user, p, 13); p += 13;
        fields[12] = get(user, p, 41);

        p = 0;
        fields[8] = get(extra, p, 21); p += 21;
        fields[9] = get(extra, p, 13); p += 13;
        fields[5] = get(extra, p, 11); p += 11;
        fields[11] = get(extra, p, 16);
        return fields;
    }

    private static int put(byte[] target, int offset, int width, String value) {
        byte[] bytes = (value == null ? "" : value).getBytes(StandardCharsets.UTF_8);
        int count = Math.min(bytes.length, width - 1);
        target[offset] = (byte) count;
        System.arraycopy(bytes, 0, target, offset + 1, count);
        return offset + width;
    }

    private static String get(byte[] source, int offset, int width) {
        int count = Math.min(source[offset] & 0xff, width - 1);
        return new String(source, offset + 1, count, StandardCharsets.UTF_8);
    }
}

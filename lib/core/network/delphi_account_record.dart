import 'dart:typed_data';

/// Fixed Delphi short-string records from Grobal2.pas at the pinned revision.
/// Each String[n] occupies n+1 bytes: one length byte followed by n data bytes.
/// The source calls FillChar(record, SizeOf(record), #0) before assigning fields,
/// so unused bytes are zero-filled.
class DelphiUserEntryData {
  const DelphiUserEntryData({
    required this.account,
    required this.password,
    required this.userName,
    required this.quiz1,
    required this.answer1,
    required this.quiz2,
    required this.answer2,
    required this.birthday,
    this.phone = '',
    this.email = '',
    this.mobilePhone = '',
    this.memo = '',
    this.memo2 = '',
    required this.socialSecurityNumber,
  });

  final String account;
  final String password;
  final String userName;
  final String socialSecurityNumber;
  final String phone;
  final String quiz1;
  final String answer1;
  final String email;
  final String quiz2;
  final String answer2;
  final String birthday;
  final String mobilePhone;
  final String memo;
  final String memo2;
}

class DelphiAccountRecordBuilder {
  DelphiAccountRecordBuilder._();

  static const int userEntrySize = 148;
  static const int userEntryAddSize = 143;
  static const int combinedSize = userEntrySize + userEntryAddSize;

  /// Returns TUserEntry followed immediately by TUserEntryAdd, exactly as
  /// ClMain.SendNewAccount / SendUpdateAccount pass to EncodeBuffer.
  /// ASCII is enforced until a verified Windows ANSI code-page encoder is
  /// configured; no UTF-8 substitution is performed.
  static Uint8List build(
    DelphiUserEntryData data, {
    Map<String, Uint8List>? ansiFields,
  }) {
    if (data.account.trim().length < 3) {
      throw ArgumentError('Account must contain at least 3 characters.');
    }
    if (data.password.length < 3) {
      throw ArgumentError('Password must contain at least 3 characters.');
    }
    _validateBirthday(data.birthday);
    _validateSocialSecurityNumber(data.socialSecurityNumber);
    if (data.quiz1.isEmpty || data.answer1.isEmpty ||
        data.quiz2.isEmpty || data.answer2.isEmpty ||
        data.userName.isEmpty || data.birthday.isEmpty) {
      throw ArgumentError('Required account registration fields are missing.');
    }

    final userEntry = BytesBuilder(copy: false)
      ..add(_shortString(data.account.trim().toLowerCase(), 10, 'account', ansiBytes: ansiFields?['account']))
      ..add(_shortString(data.password, 10, 'password', ansiBytes: ansiFields?['password']))
      ..add(_shortString(data.userName.trim(), 20, 'userName', ansiBytes: ansiFields?['userName']))
      ..add(_shortString(data.socialSecurityNumber, 14, 'SSNo', ansiBytes: ansiFields?['socialSecurityNumber']))
      ..add(_shortString(data.phone, 14, 'phone', ansiBytes: ansiFields?['phone']))
      ..add(_shortString(data.quiz1.trim(), 20, 'quiz1', ansiBytes: ansiFields?['quiz1']))
      ..add(_shortString(data.answer1.trim(), 12, 'answer1', ansiBytes: ansiFields?['answer1']))
      ..add(_shortString(data.email.trim(), 40, 'email', ansiBytes: ansiFields?['email']));

    final userEntryAdd = BytesBuilder(copy: false)
      ..add(_shortString(data.quiz2, 20, 'quiz2', ansiBytes: ansiFields?['quiz2']))
      ..add(_shortString(data.answer2.trim(), 12, 'answer2', ansiBytes: ansiFields?['answer2']))
      ..add(_shortString(data.birthday, 10, 'birthday', ansiBytes: ansiFields?['birthday']))
      ..add(_shortString(data.mobilePhone, 15, 'mobilePhone', ansiBytes: ansiFields?['mobilePhone']))
      ..add(_shortString(data.memo, 40, 'memo', ansiBytes: ansiFields?['memo']))
      ..add(_shortString(data.memo2, 40, 'memo2', ansiBytes: ansiFields?['memo2']));

    final first = userEntry.toBytes();
    final second = userEntryAdd.toBytes();
    if (first.length != userEntrySize || second.length != userEntryAddSize) {
      throw StateError(
        'Delphi account record size mismatch: ${first.length}+${second.length}.',
      );
    }
    return Uint8List.fromList([...first, ...second]);
  }

  static void _validateSocialSecurityNumber(String value) {
    final parts = value.split('-');
    if (parts.length != 2 ||
        parts[0].length != 6 ||
        parts[1].length != 7 ||
        int.tryParse(parts[0]) == null ||
        int.tryParse(parts[1]) == null) {
      throw ArgumentError('身份证号码必须为6位-7位数字格式。');
    }
    final month = int.tryParse(parts[0].substring(2, 4)) ?? 0;
    final day = int.tryParse(parts[0].substring(4, 6)) ?? 0;
    final sex = int.tryParse(parts[1].substring(0, 1)) ?? 0;
    if (month < 1 || month > 12 || day < 1 || day > 31 || sex < 1 || sex > 2) {
      throw ArgumentError('身份证号码中的月、日或性别位无效。');
    }
  }

  static void _validateBirthday(String value) {
    final fields = value.split('/');
    if (fields.length != 3) {
      throw ArgumentError('Birthday must use year/month/day format.');
    }
    final year = int.tryParse(fields[0]) ?? 0;
    final month = int.tryParse(fields[1]) ?? 0;
    final day = int.tryParse(fields[2]) ?? 0;
    if (year <= 1890 ||
        year > 2101 ||
        month < 1 ||
        month > 12 ||
        day < 1 ||
        day > 31) {
      throw ArgumentError('Birthday is outside the original client range.');
    }
  }

  static Uint8List _shortString(
    String value,
    int maxLength,
    String field, {
    Uint8List? ansiBytes,
  }) {
    final bytes = ansiBytes?.toList() ?? <int>[];
    if (ansiBytes == null) {
      for (final rune in value.runes) {
        if (rune > 0x7f) {
          throw ArgumentError(
            '$field contains non-ASCII text; Windows ANSI encoding is required.',
          );
        }
        bytes.add(rune);
      }
    }
    if (bytes.length > maxLength) {
      throw ArgumentError('$field exceeds Delphi String[$maxLength].');
    }
    final result = Uint8List(maxLength + 1);
    result[0] = bytes.length;
    result.setRange(1, bytes.length + 1, bytes);
    return result;
  }
}

class DelphiExistingUserEntry {
  const DelphiExistingUserEntry({
    required this.accountBytes,
    required this.passwordBytes,
    required this.userNameBytes,
    required this.socialSecurityNumberBytes,
    required this.phoneBytes,
    required this.quiz1Bytes,
    required this.answer1Bytes,
    required this.emailBytes,
  });

  final Uint8List accountBytes;
  final Uint8List passwordBytes;
  final Uint8List userNameBytes;
  final Uint8List socialSecurityNumberBytes;
  final Uint8List phoneBytes;
  final Uint8List quiz1Bytes;
  final Uint8List answer1Bytes;
  final Uint8List emailBytes;

  String asciiOrEmpty(Uint8List bytes) =>
      bytes.every((byte) => byte <= 0x7f)
          ? String.fromCharCodes(bytes)
          : '';
}

class DelphiAccountRecordParser {
  DelphiAccountRecordParser._();

  static DelphiExistingUserEntry parseUserEntry(Uint8List bytes) {
    if (bytes.length < DelphiAccountRecordBuilder.userEntrySize) {
      throw FormatException(
        'TUserEntry requires ${DelphiAccountRecordBuilder.userEntrySize} bytes.',
      );
    }
    var offset = 0;
    Uint8List field(int maxLength) {
      final length = bytes[offset];
      if (length > maxLength || offset + maxLength + 1 > bytes.length) {
        throw const FormatException('Invalid Delphi short-string field.');
      }
      final result = Uint8List.fromList(
        bytes.sublist(offset + 1, offset + 1 + length),
      );
      offset += maxLength + 1;
      return result;
    }

    return DelphiExistingUserEntry(
      accountBytes: field(10),
      passwordBytes: field(10),
      userNameBytes: field(20),
      socialSecurityNumberBytes: field(14),
      phoneBytes: field(14),
      quiz1Bytes: field(20),
      answer1Bytes: field(12),
      emailBytes: field(40),
    );
  }
}

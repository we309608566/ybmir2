import 'dart:typed_data';

import 'package:flutter_test/flutter_test.dart';
import 'package:ybmir2/core/network/delphi_account_record.dart';

void main() {
  group('Delphi TUserEntry records', () {

    test('uses Delphi short-string layout and exact fixed record sizes', () {
      final bytes = DelphiAccountRecordBuilder.build(
        const DelphiUserEntryData(
          account: 'hero',
          password: 'secret',
          userName: 'Hero',
          socialSecurityNumber: '900101-1234567',
          quiz1: 'Q1',
          answer1: 'A1',
          quiz2: 'Q2',
          answer2: 'A2',
          birthday: '1990/01/01',
        ),
      );

      expect(bytes.length, DelphiAccountRecordBuilder.combinedSize);
      expect(DelphiAccountRecordBuilder.userEntrySize, 148);
      expect(DelphiAccountRecordBuilder.userEntryAddSize, 143);
      expect(bytes[0], 4); // String[10] length byte for account
      expect(bytes.sublist(1, 5), [104, 101, 114, 111]);
      expect(bytes[11], 6); // password field begins after 11-byte account
      expect(bytes[22], 4); // userName field begins after 22 bytes
      expect(bytes[43], 14); // String[14] SSNo length byte
    });

    test('lowercases account and pads unused bytes with zero', () {
      final bytes = DelphiAccountRecordBuilder.build(
        const DelphiUserEntryData(
          account: 'HeRo',
          password: 'secret',
          userName: 'Hero',
          socialSecurityNumber: '900101-1234567',
          quiz1: 'Q1',
          answer1: 'A1',
          quiz2: 'Q2',
          answer2: 'A2',
          birthday: '1990/01/01',
        ),
      );

      expect(bytes[0], 4);
      expect(bytes.sublist(1, 5), [104, 101, 114, 111]);
      expect(bytes[5], 0);
      expect(bytes[6], 0);
    });

    test('parses the original TUserEntry fields for account update', () {
      final combined = DelphiAccountRecordBuilder.build(
        const DelphiUserEntryData(
          account: 'hero',
          password: 'secret',
          userName: 'Hero User',
          socialSecurityNumber: '900101-1234567',
          quiz1: 'Question',
          answer1: 'Answer',
          quiz2: 'Question 2',
          answer2: 'Answer 2',
          birthday: '1990/01/01',
        ),
      );
      final entry = DelphiAccountRecordParser.parseUserEntry(
        combined.sublist(0, DelphiAccountRecordBuilder.userEntrySize),
      );

      expect(entry.asciiOrEmpty(entry.accountBytes), 'hero');
      expect(entry.asciiOrEmpty(entry.passwordBytes), 'secret');
      expect(entry.asciiOrEmpty(entry.userNameBytes), 'Hero User');
      expect(entry.asciiOrEmpty(entry.quiz1Bytes), 'Question');
      expect(entry.asciiOrEmpty(entry.answer1Bytes), 'Answer');
    });

    test('accepts native Windows ANSI bytes without UTF-8 conversion', () {
      final bytes = DelphiAccountRecordBuilder.build(
        const DelphiUserEntryData(
          account: 'hero',
          password: 'secret',
          userName: '中文',
          socialSecurityNumber: '900101-1234567',
          quiz1: 'Q1',
          answer1: 'A1',
          quiz2: 'Q2',
          answer2: 'A2',
          birthday: '1990/01/01',
        ),
        ansiFields: {
          'userName': Uint8List.fromList([0xd6, 0xd0]),
        },
      );

      expect(bytes[22], 2);
      expect(bytes.sublist(23, 25), [0xd6, 0xd0]);
    });

    test('rejects non-ASCII until the Windows ANSI encoder is configured', () {
      expect(
        () => DelphiAccountRecordBuilder.build(
          const DelphiUserEntryData(
            account: '英雄',
            password: 'secret',
            userName: 'Hero',
            socialSecurityNumber: '900101-1234567',
            quiz1: 'Q1',
            answer1: 'A1',
            quiz2: 'Q2',
            answer2: 'A2',
            birthday: '1990/01/01',
          ),
        ),
        throwsArgumentError,
      );
    });

    test('validates original SSNo month, day and sex fields', () {
      expect(
        () => DelphiAccountRecordBuilder.build(
          const DelphiUserEntryData(
            account: 'hero',
            password: 'secret',
            userName: 'Hero',
            socialSecurityNumber: '901301-3234567',
            quiz1: 'Q1',
            answer1: 'A1',
            quiz2: 'Q2',
            answer2: 'A2',
            birthday: '1990/01/01',
          ),
        ),
        throwsArgumentError,
      );
    });

    test('validates original birthday year/month/day limits', () {
      expect(
        () => DelphiAccountRecordBuilder.build(
          const DelphiUserEntryData(
            account: 'hero',
            password: 'secret',
            userName: 'Hero',
            socialSecurityNumber: '900101-1234567',
            quiz1: 'Q1',
            answer1: 'A1',
            quiz2: 'Q2',
            answer2: 'A2',
            birthday: '1890/01/01',
          ),
        ),
        throwsArgumentError,
      );
    });

    test('rejects fields exceeding the Delphi short-string maximum', () {
      expect(
        () => DelphiAccountRecordBuilder.build(
          const DelphiUserEntryData(
            account: 'this-account-is-too-long',
            password: 'secret',
            userName: 'Hero',
            socialSecurityNumber: '900101-1234567',
            quiz1: 'Q1',
            answer1: 'A1',
            quiz2: 'Q2',
            answer2: 'A2',
            birthday: '1990/01/01',
          ),
        ),
        throwsArgumentError,
      );
    });

    test('validates required fields before creating a request record', () {
      expect(
        () => DelphiAccountRecordBuilder.build(
          const DelphiUserEntryData(
            account: 'hero',
            password: 'secret',
            userName: 'Hero',
            socialSecurityNumber: '900101-1234567',
            quiz1: '',
            answer1: 'A1',
            quiz2: 'Q2',
            answer2: 'A2',
            birthday: '1990/01/01',
          ),
        ),
        throwsArgumentError,
      );
    });
  });
}

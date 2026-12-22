import 'package:flutter_test/flutter_test.dart';
import 'package:ybmir2/core/network/delphi_account_record.dart';

void main() {
  group('Delphi TUserEntry records', () {
    const data = DelphiUserEntryData(
      account: 'HeroAccount',
      password: 'secret123',
      userName: 'Hero User',
      quiz1: 'First question',
      answer1: 'first answer',
      quiz2: 'Second question',
      answer2: 'second answer',
      birthday: '1990-01-01',
      phone: '123456789',
      email: 'hero@example.com',
      mobilePhone: '987654321',
    );

    test('uses Delphi short-string layout and exact fixed record sizes', () {
      final bytes = DelphiAccountRecordBuilder.build(
        const DelphiUserEntryData(
          account: 'hero',
          password: 'secret',
          userName: 'Hero',
          quiz1: 'Q1',
          answer1: 'A1',
          quiz2: 'Q2',
          answer2: 'A2',
          birthday: '1990-01-01',
        ),
      );

      expect(bytes.length, DelphiAccountRecordBuilder.combinedSize);
      expect(DelphiAccountRecordBuilder.userEntrySize, 138);
      expect(DelphiAccountRecordBuilder.userEntryAddSize, 143);
      expect(bytes[0], 4); // String[10] length byte for account
      expect(bytes.sublist(1, 5), [104, 101, 114, 111]);
      expect(bytes[11], 6); // password field begins after 11-byte account
      expect(bytes[22], 4); // userName field begins after 22 bytes
      expect(bytes[33], 14); // EnglishVersion TRUE SSNo literal
    });

    test('lowercases account and pads unused bytes with zero', () {
      final bytes = DelphiAccountRecordBuilder.build(
        const DelphiUserEntryData(
          account: 'HeRo',
          password: 'secret',
          userName: 'Hero',
          quiz1: 'Q1',
          answer1: 'A1',
          quiz2: 'Q2',
          answer2: 'A2',
          birthday: '1990-01-01',
        ),
      );

      expect(bytes[0], 4);
      expect(bytes.sublist(1, 5), [104, 101, 114, 111]);
      expect(bytes[5], 0);
      expect(bytes[6], 0);
    });

    test('rejects non-ASCII until the Windows ANSI encoder is configured', () {
      expect(
        () => DelphiAccountRecordBuilder.build(
          const DelphiUserEntryData(
            account: '英雄',
            password: 'secret',
            userName: 'Hero',
            quiz1: 'Q1',
            answer1: 'A1',
            quiz2: 'Q2',
            answer2: 'A2',
            birthday: '1990-01-01',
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
            quiz1: 'Q1',
            answer1: 'A1',
            quiz2: 'Q2',
            answer2: 'A2',
            birthday: '1990-01-01',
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
            quiz1: '',
            answer1: 'A1',
            quiz2: 'Q2',
            answer2: 'A2',
            birthday: '1990-01-01',
          ),
        ),
        throwsArgumentError,
      );
    });
  });
}

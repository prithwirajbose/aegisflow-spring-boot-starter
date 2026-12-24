package io.github.aegisflow.annotation.privacy;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares how a sensitive value should be masked in logs, serialization, or audit changes.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.RECORD_COMPONENT, ElementType.PARAMETER})
public @interface Mask {
    /** Selects the masking algorithm. */
    Strategy strategy() default Strategy.FULL;

    /** Number of leading characters to preserve for {@link Strategy#PARTIAL}. */
    int visibleFirst() default 0;

    /** Number of trailing characters to preserve for {@link Strategy#PARTIAL}. */
    int visibleLast() default 0;

    /**
     * Number of trailing characters to retain for phone/card masking, or trailing alphanumeric
     * characters for {@link Strategy#COUNTRY_ID}.
     */
    int keepLast() default 4;

    /** Character used to replace hidden characters. */
    char maskChar() default '*';

    /** Regular expression used by {@link Strategy#CUSTOM_REGEX}. */
    String regex() default "";

    /** Replacement text used by {@link Strategy#CUSTOM_REGEX}. */
    String replacement() default "******";

    /** Identifier family documented by {@link Strategy#COUNTRY_ID}. */
    Identifier identifier() default Identifier.GENERIC;

    /** Built-in masking strategies. */
    enum Strategy {
        /** Replaces the complete value with masking characters. */
        FULL,
        /** Masks an email address while retaining limited identifying characters. */
        EMAIL,
        /** Masks a telephone number while retaining limited identifying characters. */
        PHONE,
        /** Masks a payment-card number, optionally retaining its last digits. */
        CARD,
        /** Masks every digit of a credit-card number while preserving separators. */
        CREDIT_CARD_FULL,
        /** Masks a credit-card number except for its final four digits. */
        CREDIT_CARD_PARTIAL,
        /** Masks every digit of a bank-account number while preserving separators. */
        BANK_ACCOUNT_FULL,
        /** Masks a bank-account number except for its final four digits. */
        BANK_ACCOUNT_PARTIAL,
        /** Preserves configured leading and trailing characters. */
        PARTIAL,
        /**
         * Masks a national, tax, health, voter, passport, or other government-issued identifier.
         * Non-alphanumeric separators are preserved; {@link #keepLast()} counts retained letters
         * and digits. Select the identifier family with {@link Mask#identifier()}.
         */
        COUNTRY_ID,
        /** Applies the configured regular expression and replacement. */
        CUSTOM_REGEX
    }

    /**
     * Catalog of common government-issued identifiers for 100 selected populous or economically
     * significant countries. These labels describe the data type, not a validation rule or legal
     * classification.
     */
    enum Identifier {
        /** Generic identifier not represented by a country-specific catalog entry. */
        GENERIC,

        /** United States Social Security number. */
        US_SSN,
        /** United States Individual Taxpayer Identification Number. */
        US_ITIN,
        /** United States passport number. */
        US_PASSPORT,
        /** United States state-issued driver's license number. */
        US_DRIVER_LICENSE,

        /** China resident identity card number. */
        CN_RESIDENT_ID,

        /** India Aadhaar number. */
        IN_AADHAAR,
        /** India Permanent Account Number. */
        IN_PAN,
        /** India voter identity card (EPIC) number. */
        IN_VOTER_ID,
        /** India passport number. */
        IN_PASSPORT,

        /** Indonesia national identity number (NIK). */
        ID_NIK,
        /** Indonesia taxpayer identification number (NPWP). */
        ID_NPWP,

        /** Pakistan Computerized National Identity Card number. */
        PK_CNIC,
        /** Pakistan National Tax Number. */
        PK_NTN,

        /** Nigeria National Identification Number. */
        NG_NIN,
        /** Nigeria Bank Verification Number. */
        NG_BVN,

        /** Brazil Cadastro de Pessoas Fisicas number. */
        BR_CPF,
        /** Brazil general identity document number (RG). */
        BR_RG,

        /** Bangladesh national identity card number. */
        BD_NID,

        /** Russia taxpayer identification number (INN). */
        RU_INN,
        /** Russia individual insurance account number (SNILS). */
        RU_SNILS,
        /** Russia internal passport number. */
        RU_PASSPORT,

        /** Ethiopia Fayda digital identity number. */
        ET_FAYDA_ID,

        /** Mexico population registry code (CURP). */
        MX_CURP,
        /** Mexico federal taxpayer registry code (RFC). */
        MX_RFC,

        /** Japan Individual Number (My Number). */
        JP_MY_NUMBER,
        /** Japan passport number. */
        JP_PASSPORT,

        /** Egypt national identity number. */
        EG_NATIONAL_ID,

        /** Philippines PhilSys permanent identity number (PSN). */
        PH_PSN,
        /** Philippines taxpayer identification number (TIN). */
        PH_TIN,

        /** Democratic Republic of the Congo national identity number. */
        CD_NATIONAL_ID,

        /** Vietnam citizen identity card number (CCCD). */
        VN_CITIZEN_ID,
        /** Vietnam personal tax identification number. */
        VN_TAX_ID,

        /** Iran national identity code. */
        IR_NATIONAL_CODE,

        /** Turkey Republic identity number (TCKN). */
        TR_TCKN,
        /** Turkey tax identification number. */
        TR_TAX_ID,

        /** Germany tax identification number (Steuer-ID). */
        DE_STEUER_ID,
        /** Germany identity card number (Personalausweis). */
        DE_PERSONALAUSWEIS,

        /** Thailand national identification number. */
        TH_NATIONAL_ID,

        /** United Kingdom National Insurance number. */
        GB_NINO,
        /** United Kingdom National Health Service number. */
        GB_NHS_NUMBER,
        /** United Kingdom passport number. */
        GB_PASSPORT,
        /** United Kingdom driving licence number. */
        GB_DRIVER_LICENSE,

        /** France social security number (NIR). */
        FR_NIR,
        /** France national identity card number (CNI). */
        FR_CNI,

        /** Tanzania national identity number (NIN). */
        TZ_NIN,

        /** South Africa identity document number. */
        ZA_ID_NUMBER,
        /** South Africa passport number. */
        ZA_PASSPORT,

        /** Italy fiscal code (codice fiscale). */
        IT_CODICE_FISCALE,
        /** Italy identity card number. */
        IT_ID_CARD,

        /** Kenya national identity card number. */
        KE_NATIONAL_ID,
        /** Kenya Revenue Authority personal identification number. */
        KE_KRA_PIN,

        /** Myanmar National Registration Card number. */
        MM_NRC,

        /** Colombia citizenship identity number (cédula). */
        CO_CEDULA,
        /** Colombia tax identification number (NIT). */
        CO_NIT,

        /** South Korea resident registration number (RRN). */
        KR_RRN,
        /** South Korea alien registration number. */
        KR_ALIEN_REGISTRATION,

        /** Sudan national number. */
        SD_NATIONAL_NUMBER,

        /** Uganda national identification number (NIN). */
        UG_NIN,

        /** Spain national identity document number (DNI). */
        ES_DNI,
        /** Spain foreigner identity number (NIE). */
        ES_NIE,
        /** Spain tax identification number (NIF). */
        ES_NIF,

        /** Algeria national identity card number. */
        DZ_NATIONAL_ID,
        /** Algeria tax identification number (NIF). */
        DZ_NIF,

        /** Iraq unified national card number. */
        IQ_NATIONAL_CARD,

        /** Argentina national identity document number (DNI). */
        AR_DNI,
        /** Argentina unique labor identification code (CUIL). */
        AR_CUIL,
        /** Argentina tax identification code (CUIT). */
        AR_CUIT,

        /** Afghanistan electronic or paper identity document number (Tazkira). */
        AF_TAZKIRA,

        /** Yemen national identity card number. */
        YE_NATIONAL_ID,

        /** Canada Social Insurance Number. */
        CA_SIN,
        /** Canada provincial or territorial health card number. */
        CA_HEALTH_CARD,
        /** Canada passport number. */
        CA_PASSPORT,
        /** Canada provincial or territorial driver's licence number. */
        CA_DRIVER_LICENSE,

        /** Poland personal identification number (PESEL). */
        PL_PESEL,
        /** Poland taxpayer identification number (NIP). */
        PL_NIP,

        /** Morocco national identity card number (CIN/CNIE). */
        MA_CIN,
        /** Morocco tax identification number. */
        MA_TAX_ID,

        /** Saudi Arabia national identity number. */
        SA_NATIONAL_ID,
        /** Saudi Arabia resident identity number (Iqama). */
        SA_IQAMA,

        /** Uzbekistan personal identification number of an individual (PINFL). */
        UZ_PINFL,
        /** Uzbekistan passport number. */
        UZ_PASSPORT,

        /** Peru national identity document number (DNI). */
        PE_DNI,
        /** Peru taxpayer registry number (RUC). */
        PE_RUC,

        /** Malaysia national registration identity card number (MyKad). */
        MY_MYKAD,
        /** Malaysia taxpayer identification number. */
        MY_TIN,

        /** Angola identity card number (Bilhete de Identidade). */
        AO_BI,

        /** Mozambique identity card number (BI). */
        MZ_BI,
        /** Mozambique taxpayer identification number (NUIT). */
        MZ_NUIT,

        /** Ghana Card personal identification number. */
        GH_GHANA_CARD_PIN,
        /** Ghana taxpayer identification number. */
        GH_TIN,

        /** Ukraine taxpayer registration number (RNOKPP). */
        UA_RNOKPP,
        /** Ukraine passport number. */
        UA_PASSPORT,

        /** Nepal citizenship certificate number. */
        NP_CITIZENSHIP_NUMBER,

        /** Madagascar national identity card number (CIN). */
        MG_CIN,

        /** Australia Tax File Number. */
        AU_TFN,
        /** Australia Medicare number. */
        AU_MEDICARE,
        /** Australia passport number. */
        AU_PASSPORT,
        /** Australia state or territory driver's licence number. */
        AU_DRIVER_LICENSE,

        /** New Zealand Inland Revenue Department number. */
        NZ_IRD,
        /** New Zealand National Health Index number. */
        NZ_NHI,
        /** New Zealand passport number. */
        NZ_PASSPORT,
        /** New Zealand driver licence number. */
        NZ_DRIVER_LICENSE,

        /** Chilean national identity and tax number (RUN/RUT). */
        CL_RUN,
        /** Chilean passport number. */
        CL_PASSPORT,

        /** Netherlands citizen service number (BSN). */
        NL_BSN,
        /** Netherlands passport number. */
        NL_PASSPORT,

        /** Belgium national register number. */
        BE_NATIONAL_NUMBER,
        /** Belgium social security identification number (NISS). */
        BE_NISS,
        /** Belgium passport number. */
        BE_PASSPORT,

        /** Switzerland old-age and survivors' insurance number (AHV/AVS). */
        CH_AHV,
        /** Switzerland identity card number. */
        CH_ID_CARD,
        /** Switzerland passport number. */
        CH_PASSPORT,

        /** Austria social insurance number (SVNR). */
        AT_SVNR,
        /** Austria passport number. */
        AT_PASSPORT,

        /** Sweden personal identity number (personnummer). */
        SE_PERSONNUMMER,
        /** Sweden coordination number (samordningsnummer). */
        SE_SAMORDNINGSNUMMER,
        /** Sweden passport number. */
        SE_PASSPORT,

        /** Norway national identity number (fødselsnummer). */
        NO_FODSELSNUMMER,
        /** Norway D-number. */
        NO_D_NUMBER,
        /** Norway passport number. */
        NO_PASSPORT,

        /** Denmark civil registration number (CPR). */
        DK_CPR,
        /** Denmark passport number. */
        DK_PASSPORT,

        /** Finland personal identity code (HETU). */
        FI_HETU,
        /** Finland passport number. */
        FI_PASSPORT,

        /** Ireland Personal Public Service Number (PPSN). */
        IE_PPSN,
        /** Ireland passport number. */
        IE_PASSPORT,

        /** Portugal tax identification number (NIF). */
        PT_NIF,
        /** Portugal citizen card number. */
        PT_CITIZEN_CARD,
        /** Portugal social security identification number (NISS). */
        PT_NISS,

        /** Greece social security number (AMKA). */
        GR_AMKA,
        /** Greece tax identification number (AFM). */
        GR_AFM,
        /** Greece identity card number. */
        GR_ID_CARD,

        /** Czechia birth number (rodné číslo). */
        CZ_RODNE_CISLO,
        /** Czechia passport number. */
        CZ_PASSPORT,

        /** Romania personal numerical code (CNP). */
        RO_CNP,
        /** Romania passport number. */
        RO_PASSPORT,

        /** Hungary social security identification number (TAJ). */
        HU_TAJ,
        /** Hungary tax identification sign (adóazonosító jel). */
        HU_ADO,
        /** Hungary identity card number. */
        HU_ID_CARD,

        /** Bulgaria unified civil number (EGN). */
        BG_EGN,
        /** Bulgaria identity card number. */
        BG_ID_CARD,

        /** Serbia unique master citizen number (JMBG). */
        RS_JMBG,
        /** Serbia passport number. */
        RS_PASSPORT,

        /** Croatia personal identification number (OIB). */
        HR_OIB,
        /** Croatia identity card number. */
        HR_ID_CARD,

        /** Slovakia birth number (rodné číslo). */
        SK_RODNE_CISLO,
        /** Slovakia passport number. */
        SK_PASSPORT,

        /** Slovenia unique personal identification number (EMŠO). */
        SI_EMSO,
        /** Slovenia tax number (davčna številka). */
        SI_DAVCNA,
        /** Slovenia passport number. */
        SI_PASSPORT,

        /** Lithuania personal identification code (asmens kodas). */
        LT_ASMENS_KODAS,
        /** Lithuania passport number. */
        LT_PASSPORT,

        /** Latvia personal identity number (personas kods). */
        LV_PERSONAL_CODE,
        /** Latvia passport number. */
        LV_PASSPORT,

        /** Estonia personal identification code (isikukood). */
        EE_IK,
        /** Estonia passport number. */
        EE_PASSPORT,

        /** Belarus personal identification number. */
        BY_PERSONAL_ID,
        /** Belarus passport number. */
        BY_PASSPORT,

        /** Azerbaijan personal identification number (FIN). */
        AZ_FIN,
        /** Azerbaijan identity card number. */
        AZ_ID_CARD,

        /** Kazakhstan individual identification number (IIN). */
        KZ_IIN,
        /** Kazakhstan passport number. */
        KZ_PASSPORT,

        /** Singapore national registration identity card number (NRIC). */
        SG_NRIC,
        /** Singapore foreign identification number (FIN). */
        SG_FIN,
        /** Singapore passport number. */
        SG_PASSPORT,

        /** United Arab Emirates Emirates ID number. */
        AE_EMIRATES_ID,
        /** United Arab Emirates passport number. */
        AE_PASSPORT,

        /** Israel identity card number (Teudat Zehut). */
        IL_TEUDAT_ZEHUT,
        /** Israel passport number. */
        IL_PASSPORT,

        /** Taiwan national identity card number. */
        TW_NATIONAL_ID,
        /** Taiwan passport number. */
        TW_PASSPORT,

        /** Qatar personal identification number (QID). */
        QA_QID,
        /** Qatar passport number. */
        QA_PASSPORT,

        /** Kuwait civil identification number. */
        KW_CIVIL_ID,
        /** Kuwait passport number. */
        KW_PASSPORT,

        /** Oman civil number. */
        OM_CIVIL_ID,
        /** Oman passport number. */
        OM_PASSPORT,

        /** Jordan national number. */
        JO_NATIONAL_NUMBER,
        /** Jordan passport number. */
        JO_PASSPORT,

        /** Lebanon identity card number. */
        LB_NATIONAL_ID,
        /** Lebanon passport number. */
        LB_PASSPORT,

        /** Tunisia national identity card number (CIN). */
        TN_CIN,
        /** Tunisia passport number. */
        TN_PASSPORT,

        /** Libya national number. */
        LY_NATIONAL_NUMBER,
        /** Libya passport number. */
        LY_PASSPORT,

        /** Senegal national identity card number (CNI). */
        SN_CNI,
        /** Senegal national identification number (NIN). */
        SN_NIN,
        /** Senegal passport number. */
        SN_PASSPORT,

        /** Côte d'Ivoire national identity card number (CNI). */
        CI_CNI,
        /** Côte d'Ivoire passport number. */
        CI_PASSPORT,

        /** Cameroon national identity card number (CNI). */
        CM_CNI,
        /** Cameroon taxpayer identification number (NIU). */
        CM_NIU,
        /** Cameroon passport number. */
        CM_PASSPORT,

        /** Zimbabwe national identity number. */
        ZW_NATIONAL_ID,
        /** Zimbabwe passport number. */
        ZW_PASSPORT,

        /** Zambia national registration card number (NRC). */
        ZM_NRC,
        /** Zambia taxpayer identification number (TPIN). */
        ZM_TPIN,

        /** Malawi national identity number. */
        MW_NATIONAL_ID,
        /** Malawi passport number. */
        MW_PASSPORT,

        /** Rwanda national identity number. */
        RW_NATIONAL_ID,
        /** Rwanda taxpayer identification number (TIN). */
        RW_TIN,

        /** Burkina Faso national identity card number (CNIB). */
        BF_CNIB,
        /** Burkina Faso tax identifier (IFU). */
        BF_IFU,

        /** Mali national identity number (NINA). */
        ML_NINA,
        /** Mali passport number. */
        ML_PASSPORT,

        /** Niger national identity number (NINA). */
        NE_NINA,
        /** Niger passport number. */
        NE_PASSPORT,

        /** Somalia national identity number. */
        SO_NATIONAL_ID,
        /** Somalia passport number. */
        SO_PASSPORT
    }
}

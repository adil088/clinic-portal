import {
  ArrowLeft as ArrowLeftGlyph, ArrowRight as ArrowRightGlyph, ArrowsClockwise, BellRinging, BellSlash as BellSlashGlyph, Buildings, CalendarCheck as CalendarCheckGlyph,
  CalendarDots, CallBell as CallBellGlyph, CaretLeft as CaretLeftGlyph, CaretRight as CaretRightGlyph, ChartBar as ChartBarGlyph, ChatCircleText, Check as CheckGlyph,
  CheckCircle as CheckCircleGlyph, Checks as ChecksGlyph, CircleNotch, ClipboardText, Clock as ClockGlyph, Copy as CopyGlyph, CurrencyInr, DeviceMobile, Drop,
  EnvelopeSimple, Eye as EyeGlyph, EyeSlash as EyeSlashGlyph, FilePdf as FilePdfGlyph, FileXls, FirstAidKit as FirstAidKitGlyph, FloppyDisk, GearSix, Heart,
  Heartbeat as HeartbeatGlyph, Hospital as HospitalGlyph, IdentificationCard, Key as KeyGlyph, MagicWand, MagnifyingGlass, NotePencil, PaperPlaneTilt, PauseCircle as PauseCircleGlyph,
  PencilSimple, Phone as PhoneGlyph, Pill as PillGlyph, PlayCircle as PlayCircleGlyph, Plus as PlusGlyph, Prescription as PrescriptionGlyph, Prohibit as ProhibitGlyph,
  Pulse as PulseGlyph, Scales, ShieldCheck as ShieldCheckGlyph, SignIn as SignInGlyph, SignOut as SignOutGlyph, Signature as SignatureGlyph, Siren as SirenGlyph,
  SquaresFour, Stethoscope as StethoscopeGlyph, Thermometer as ThermometerGlyph, Trash as TrashGlyph, Tray as TrayGlyph, TrendUp as TrendUpGlyph, User as UserGlyph,
  UserFocus, UserPlus as UserPlusGlyph, Users, Warning as WarningGlyph, WarningCircle as WarningCircleGlyph, WhatsappLogo, WifiSlash as WifiSlashGlyph,
  Wind, X as XGlyph, XCircle as XCircleGlyph, type Icon as Glyph, type IconWeight,
} from '@phosphor-icons/react'

/**
 * Every icon of the portal, so that one thing looks the same on all pages. Things are drawn in two tones and
 * actions in bold lines. Icons are always decoration: the words next to them carry the meaning.
 */
const icon = (Picture: Glyph, usual: IconWeight) =>
  function Icon({ className = '', weight = usual }: { className?: string; weight?: IconWeight }) {
    return <Picture className={`icon ${className}`} weight={weight} aria-hidden="true" />
  }
export type Icon = ReturnType<typeof icon>

// things
export const Bell = icon(BellRinging, 'duotone')
export const BellSlash = icon(BellSlashGlyph, 'duotone')
export const Building = icon(Buildings, 'duotone')
export const Calendar = icon(CalendarDots, 'duotone')
export const CalendarCheck = icon(CalendarCheckGlyph, 'duotone')
export const CallBell = icon(CallBellGlyph, 'duotone')
export const ChartBar = icon(ChartBarGlyph, 'duotone')
export const ChatText = icon(ChatCircleText, 'duotone')
export const Clipboard = icon(ClipboardText, 'duotone')
export const Clock = icon(ClockGlyph, 'duotone')
export const Dashboard = icon(SquaresFour, 'duotone')
export const FileExcel = icon(FileXls, 'duotone')
export const FilePdf = icon(FilePdfGlyph, 'duotone')
export const FirstAidKit = icon(FirstAidKitGlyph, 'duotone')
export const Heartbeat = icon(HeartbeatGlyph, 'duotone')
export const Hospital = icon(HospitalGlyph, 'duotone')
export const IdCard = icon(IdentificationCard, 'duotone')
export const Key = icon(KeyGlyph, 'duotone')
export const Mail = icon(EnvelopeSimple, 'duotone')
export const Phone = icon(PhoneGlyph, 'duotone')
export const Pill = icon(PillGlyph, 'duotone')
export const Prescription = icon(PrescriptionGlyph, 'duotone')
export const Rupee = icon(CurrencyInr, 'bold')
export const Gear = icon(GearSix, 'duotone')
export const ShieldCheck = icon(ShieldCheckGlyph, 'duotone')
export const Signature = icon(SignatureGlyph, 'duotone')
export const Siren = icon(SirenGlyph, 'duotone')
export const Smartphone = icon(DeviceMobile, 'duotone')
export const Stethoscope = icon(StethoscopeGlyph, 'duotone')
export const Tray = icon(TrayGlyph, 'duotone')
export const TrendUp = icon(TrendUpGlyph, 'bold')
export const Person = icon(UserGlyph, 'duotone')
export const PersonSearch = icon(UserFocus, 'duotone')
export const People = icon(Users, 'duotone')
export const WhatsApp = icon(WhatsappLogo, 'duotone')
export const WifiSlash = icon(WifiSlashGlyph, 'duotone')

// measurements
export const BloodDrop = icon(Drop, 'duotone')
export const BloodPressure = icon(Heart, 'duotone')
export const Breath = icon(Wind, 'duotone')
export const Pulse = icon(PulseGlyph, 'bold')
export const Thermometer = icon(ThermometerGlyph, 'duotone')
export const Weight = icon(Scales, 'duotone')

// states
export const CheckCircle = icon(CheckCircleGlyph, 'fill')
export const Checks = icon(ChecksGlyph, 'bold')
export const PauseCircle = icon(PauseCircleGlyph, 'fill')
export const PlayCircle = icon(PlayCircleGlyph, 'fill')
export const Prohibit = icon(ProhibitGlyph, 'bold')
export const Spinner = icon(CircleNotch, 'bold')
export const Warning = icon(WarningGlyph, 'fill')
export const WarningCircle = icon(WarningCircleGlyph, 'fill')
export const XCircle = icon(XCircleGlyph, 'fill')

// actions
export const ArrowLeft = icon(ArrowLeftGlyph, 'bold')
export const ArrowRight = icon(ArrowRightGlyph, 'bold')
export const CaretLeft = icon(CaretLeftGlyph, 'bold')
export const CaretRight = icon(CaretRightGlyph, 'bold')
export const Check = icon(CheckGlyph, 'bold')
export const Copy = icon(CopyGlyph, 'bold')
export const Eye = icon(EyeGlyph, 'bold')
export const EyeSlash = icon(EyeSlashGlyph, 'bold')
export const Pencil = icon(PencilSimple, 'bold')
export const PersonAdd = icon(UserPlusGlyph, 'bold')
export const PersonEdit = icon(NotePencil, 'bold')
export const Plus = icon(PlusGlyph, 'bold')
export const Refresh = icon(ArrowsClockwise, 'bold')
export const Save = icon(FloppyDisk, 'bold')
export const Search = icon(MagnifyingGlass, 'bold')
export const Send = icon(PaperPlaneTilt, 'bold')
export const SignIn = icon(SignInGlyph, 'bold')
export const SignOut = icon(SignOutGlyph, 'bold')
export const Trash = icon(TrashGlyph, 'bold')
export const Wand = icon(MagicWand, 'bold')
export const X = icon(XGlyph, 'bold')

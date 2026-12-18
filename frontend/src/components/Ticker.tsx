import { useTranslation } from 'react-i18next'

/** The "never pay" strip. Decorative: the same advice is in the scam guide. */
export function Ticker() {
  const { t } = useTranslation()
  const line = `${t('jobs.ticker').toUpperCase()} ✕ `.repeat(4)
  return (
    <div aria-hidden className="overflow-hidden border-b-[3px] border-[#031a19] bg-lime font-mono text-xs font-bold whitespace-nowrap text-[#06302f]">
      <div className="nsb-ticker flex w-max py-2">
        <span className="pr-6">{line}</span>
        <span className="pr-6">{line}</span>
      </div>
    </div>
  )
}

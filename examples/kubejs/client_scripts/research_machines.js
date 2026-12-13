// ResearchLib: 研究所・研究台の GUI に描き足す(client_scripts)
// 位置は GUI の左上からのピクセル。event.background は組み込みの部品より前、それ以外は最後(アイテムより手前)。
ResearchLibEvents.drawGui('mypack:advanced_lab', event => {
  if (event.background) {
    event.cancel('productivity_bar') // 組み込みの部品を描かない
    return
  }
  event.fill(120, 4, 40, 8, 0xFF203040)
  event.fill(121, 5, Math.round(38 * event.progress), 6, 0xFF55FFFF)
  if (event.active) event.text(Text.of('ON'), 100, 4, 0x2E8B57)
})

ResearchLibEvents.guiTooltip('mypack:advanced_lab', event => {
  if (event.isHovering(120, 4, 40, 8)) event.add(Text.of(Math.round(event.progress * 100) + '%'))
})

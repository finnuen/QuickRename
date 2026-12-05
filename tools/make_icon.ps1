param(
  [string]$Res = "$PSScriptRoot\..\app\src\main\res"
)

# Draws the adaptive icon foreground: the letters "Aa" in white, on transparency.
# The launcher supplies the teal background from values/colors.xml and masks the
# 432x432 canvas itself, so the artwork stays inside the central safe zone.
Add-Type -AssemblyName System.Drawing

$canvas = 432
$bmp = New-Object System.Drawing.Bitmap($canvas, $canvas)
$g = [System.Drawing.Graphics]::FromImage($bmp)
$g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::HighQuality
$g.TextRenderingHint = [System.Drawing.Text.TextRenderingHint]::AntiAliasGridFit
$g.Clear([System.Drawing.Color]::Transparent)

$font = New-Object System.Drawing.Font("Segoe UI", 148, [System.Drawing.FontStyle]::Bold, [System.Drawing.GraphicsUnit]::Pixel)
$format = New-Object System.Drawing.StringFormat
$format.Alignment = [System.Drawing.StringAlignment]::Center
$format.LineAlignment = [System.Drawing.StringAlignment]::Center

$rect = New-Object System.Drawing.RectangleF(0, 6, $canvas, $canvas)
$g.DrawString("Aa", $font, [System.Drawing.Brushes]::White, $rect, $format)

$out = Join-Path (Resolve-Path $Res).Path "drawable-nodpi"
New-Item -ItemType Directory -Force -Path $out | Out-Null
$bmp.Save((Join-Path $out "ic_launcher_foreground.png"), [System.Drawing.Imaging.ImageFormat]::Png)

$g.Dispose()
$bmp.Dispose()
$font.Dispose()
Write-Output (Join-Path $out "ic_launcher_foreground.png")

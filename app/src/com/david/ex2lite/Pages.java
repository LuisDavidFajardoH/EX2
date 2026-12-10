package com.david.ex2lite;

/** Páginas web que ve el iPhone al conectarse a la pantalla. */
final class Pages {
    private Pages() {}

    private static final String HEAD = """
            <!doctype html><html lang="es"><head><meta charset="utf-8">
            <meta name="viewport" content="width=device-width,initial-scale=1">
            <title>EX2 Lite</title>
            <style>
            body{font-family:-apple-system,Helvetica,Arial,sans-serif;background:#0b0d10;color:#eee;margin:0;padding:22px;max-width:640px;margin:auto}
            h1{font-size:22px;letter-spacing:.12em;color:#19e6ff;margin:6px 0 18px}
            h2{font-size:13px;letter-spacing:.2em;color:#8a909a;margin:26px 0 8px}
            input,button{font-size:18px;border-radius:12px;border:1px solid #333;padding:14px;background:#171a1f;color:#eee;width:100%;box-sizing:border-box}
            button{background:#19e6ff;color:#001418;font-weight:700;border:0;margin-top:10px}
            .row{background:#171a1f;border-radius:12px;padding:12px;margin-top:10px;font-size:14px;word-break:break-all}
            .bar{height:8px;background:#2a2e35;border-radius:4px;margin-top:8px;overflow:hidden}
            .bar div{height:100%;width:0;background:#19e6ff}
            .ok{color:#6dff9a}.err{color:#ff7a7a}
            </style></head><body><h1>EX2 LITE</h1>
            """;

    static final String LOGIN = HEAD + """
            <h2>CODIGO DE LA PANTALLA</h2>
            <input id="pin" inputmode="numeric" maxlength="6" placeholder="6 digitos" autofocus>
            <button onclick="go()">ENTRAR</button>
            <div id="m" class="err"></div>
            <script>
            function go(){
              var x=new XMLHttpRequest();x.open('POST','/login');
              x.onload=function(){ if(x.status==200){location.reload();} else {document.getElementById('m').textContent=x.responseText;} };
              x.onerror=function(){document.getElementById('m').textContent='No hay conexion con la pantalla';};
              x.send('pin='+document.getElementById('pin').value);
            }
            </script></body></html>
            """;

    static final String MAIN = HEAD + """
            <h2>ENVIAR ARCHIVOS (VIDEO, AUDIO, SUBTITULOS, APK)</h2>
            <input id="f" type="file" multiple accept="video/*,audio/*,.mkv,.srt,.mp4,.mov,.webm,.apk,.apkm,.xapk,.apks">
            <button onclick="subir()">SUBIR A LA PANTALLA</button>
            <div id="lista"></div>
            <h2>INFORMES DE LA PANTALLA</h2>
            <div class="row"><a href="/f/ex2lite_diagnostico.txt" style="color:#19e6ff">Diagnostico completo</a><br>
            <a href="/f/ex2lite_propiedades.txt" style="color:#19e6ff">Propiedades del carro</a><br>
            <a href="/f/ex2lite_video_usb.txt" style="color:#19e6ff">Diagnostico de video y USB</a><br>
            <a href="/f/ex2lite_carro.txt" style="color:#19e6ff">Carro en vivo (ultima foto guardada)</a></div>
            <h2>ENVIAR UN ENLACE</h2>
            <input id="u" type="url" placeholder="https://...">
            <button onclick="enlace()">ENVIAR ENLACE</button>
            <div id="m"></div>
            <script>
            function subir(){
              var fs=document.getElementById('f').files;
              if(!fs.length){alert('Elige un archivo primero');return;}
              for(var i=0;i<fs.length;i++){ sube(fs[i]); }
            }
            function sube(f){
              var lista=document.getElementById('lista');
              var r=document.createElement('div');r.className='row';
              r.innerHTML=f.name+' ('+Math.round(f.size/1048576)+' MB)<div class="bar"><div></div></div><span></span>';
              lista.appendChild(r);
              var bar=r.querySelector('.bar div'),st=r.querySelector('span');
              var x=new XMLHttpRequest();
              x.open('POST','/upload?name='+encodeURIComponent(f.name));
              x.upload.onprogress=function(e){ if(e.lengthComputable){bar.style.width=(100*e.loaded/e.total)+'%';} };
              x.onload=function(){ if(x.status==200){st.className='ok';st.textContent=(/\\.(apk|apkm|xapk|apks)$/i.test(f.name)?'Listo. Para instalarla, toca INSTALAR en la pantalla del carro':'Listo en la pantalla');bar.style.width='100%';}
                                   else {st.className='err';st.textContent=x.responseText||('Error '+x.status);} };
              x.onerror=function(){st.className='err';st.textContent='Se corto la conexion';};
              x.send(f);
            }
            function enlace(){
              var u=document.getElementById('u').value,m=document.getElementById('m');
              var x=new XMLHttpRequest();x.open('POST','/link');
              x.onload=function(){ m.className=x.status==200?'ok':'err'; m.textContent=x.status==200?'Enlace enviado. Tocalo en la pantalla para abrirlo.':x.responseText; };
              x.onerror=function(){m.className='err';m.textContent='No hay conexion con la pantalla';};
              x.send(u);
            }
            </script></body></html>
            """;
}

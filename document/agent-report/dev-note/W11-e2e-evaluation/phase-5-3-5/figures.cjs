// Vector figures are derived solely from the phase tables.
const fs=require('node:fs')
function load(name){
  const [head,...lines]=fs.readFileSync(__dirname+'/'+name+'.csv','utf8').trim().split(/\r?\n/)
  return lines.map(line=>Object.fromEntries(head.split(',').map((k,i)=>[k,line.split(',')[i]])))
}
const navy='#153452',green='#00796d',red='#a43c33',gold='#f2bf51',muted='#47637b',grid='#dae3ea'
const fmt=(x,d=2)=>Number(x).toFixed(d).replace('.',',')
let s
const txt=(x,y,v,size=19,c=navy,w=400,a='start')=>s+='<text x="'+x+'" y="'+y+'" font-size="'+size+'" fill="'+c+'" font-weight="'+w+'" text-anchor="'+a+'">'+v+'</text>'
const box=(x,y,w,h,c)=>s+='<rect x="'+x+'" y="'+y+'" width="'+w+'" height="'+h+'" fill="'+c+'"/>'
const dot=(x,y,c,r=7)=>s+='<circle cx="'+x+'" cy="'+y+'" r="'+r+'" fill="'+c+'"/>'
function start(title,note){
  s='<svg xmlns="http://www.w3.org/2000/svg" width="1200" height="660" viewBox="0 0 1200 660" font-family="Arial, sans-serif"><title>'+title+'</title>'
  box(0,0,1200,660,'white');box(45,32,6,68,green);txt(68,59,title,32,navy,700);txt(68,94,note,20,muted)
}
function end(name,footer){
  box(45,595,1110,1,grid);txt(45,632,footer,18,muted)
  fs.writeFileSync(__dirname+'/'+name+'.svg',s+'</svg>\n')
}
const labels=['E0   Xác định','E1   Workflow','E2   Đơn tác tử','E3   Tuần tự','E4   Song song']
const a=load('metrics').filter(x=>x.group==='live')
start('Kết quả tạo lịch trên Sol','Mỗi cấu hình có 24 lượt. Các lượt gián đoạn vẫn nằm trong mẫu.')
;['Thành công','Một phần','Dự phòng'].forEach((v,i)=>{box(245+i*257,135,21,21,[green,gold,red][i]);txt(278+i*257,153,v,20)})
a.forEach((row,i)=>{
  const y=192+i*76;txt(46,y+34,labels[i],21,navy,600)
  let x=245
  ;['success','partial','fallback'].forEach((key,j)=>{
    const n=Number(row[key]);if(!n)return
    box(x,y,n*37,50,[green,gold,red][j]);txt(x+n*18.5,y+33,n,23,j===1?navy:'white',700,'middle');x+=n*37
  })
})
end('outcomes','Nguồn W11 T07 Live Product  •  120 lượt  •  Offline có 24/24 lượt thành công ở mỗi cấu hình theo kịch bản.')
start('Thời gian từ khi nhận yêu cầu đến kết quả backend','Đơn vị giây  •  24 lượt mỗi cấu hình  •  Hai bảng dùng thang đo riêng.')
dot(48,142,green);txt(64,149,'p50');dot(125,142,navy);txt(141,149,'p95')
const timing=load('latency')
;['live','offline'].forEach((g,j)=>{
  const x=232+j*483,scale=j?3.2:50
  txt(x,151,j?'Offline · mô phỏng':'Live · Sol',23,navy,700)
  for(let k=0;k<=4;k++){const X=x+k*68;box(X,185,1,344,grid);txt(X,557,fmt(k*scale/4,1),16,muted,400,'middle')}
  txt(x+445,180,'p50  /  p95',16,muted,400,'end')
  timing.filter(r=>r.group===g&&r.metric==='ms').forEach((r,i)=>{
    const y=219+68*i,lo=x+272*r.p50/1000/scale,hi=x+272*r.p95/1000/scale
    if(!j)txt(45,y+7,labels[i],20,navy,600)
    box(lo,y-2,hi-lo,4,'#99aeba');dot(lo,y,green,6);dot(hi,y,navy,6)
    txt(x+445,y+6,fmt(r.p50/1000)+'  /  '+fmt(r.p95/1000),18,navy,600,'end')
  })
})
end('latency','Nguồn W11 Product  •  Phân vị nội suy M4 v1  •  Không bao gồm thời gian dựng môi trường hoặc hiển thị giao diện.')
start('Chênh lệch thời gian giữa E4 và E3','E4 trừ E3, đơn vị giây  •  Mỗi chấm là một cặp cùng workload và lần lặp. Giá trị âm nghĩa là E4 nhanh hơn.')
const d=load('deltas').filter(x=>x.pair==='E4-E3')
const X=v=>190+v*44+220
for(let k=-5;k<=15;k+=5){box(X(k),167,k?1:2,370,k?grid:navy);txt(X(k),564,k,18,muted,400,'middle')}
;['live','offline'].forEach((g,j)=>{dot(400+j*186,135,j?navy:green);txt(416+j*186,141,j?'Offline':'Live')})
;[...new Set(d.map(x=>x.id.split('-')[0]))].forEach((v,i)=>{
  const y=191+i*46;txt(46,y+7,v,19,navy,600);box(190,y,882,1,grid)
  d.filter(x=>x.id.startsWith(v+'-')).forEach(r=>{
    const live=r.group==='live',dy=(Number(r.id.split('-')[2])-2)*5
    dot(X(r.deltaMs/1000),y+(live?-10:10)+dy,live?green:navy,4.5)
  })
})
end('paired','Nguồn W11 Product  •  24 cặp mỗi nhóm  •  Độ lệch dọc giúp phân biệt ba lần lặp, không biểu diễn thời gian.')

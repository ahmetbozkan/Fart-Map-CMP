"""New direction: misprinted gag-comic. Flat ink-and-halftone, color printed slightly off the lines, cream die-cut edge."""
import json,math,os
FITS=json.load(open("fits.json")) if os.path.exists("fits.json") else {}
K,CREAM,GAS,GASL,GASD='#120E14','#FFF4DC','#7CFF3A','#E4FF8A','#2FA82A'
class Art:
    def __init__(s,n,fit=(1,0,0)): s.n=n; s.fit=fit; s.i=0; s.under=[]; s.top=[]
    def part(s,d,c,dark=None,t='',sh=(34,-40),w=13,sil=True,off=(7,-6),k=1,deco='',il=None):
        s.i+=1; i=f'{s.n}{s.i}'; g=f'<g transform="{t}">'
        if sil: s.under.append(f'{g}<path d="{d}" stroke-width="{62/k}"/></g>')
        o=f'{g}<path d="{d}" fill="{CREAM}"/><g transform="translate({off[0]/k} {off[1]/k})"><path d="{d}" fill="{c}"/>{deco}'
        if dark: o+=f'<mask id="h{i}" maskUnits="userSpaceOnUse" x="-1200" y="-1200" width="3400" height="3400"><path d="{d}" fill="#fff"/><path d="{d}" fill="#000" transform="translate({sh[0]/k} {sh[1]/k})"/></mask><pattern id="p{i}" width="{17/k}" height="{17/k}" patternUnits="userSpaceOnUse" patternTransform="rotate(28)"><circle cx="{8.5/k}" cy="{8.5/k}" r="{6.6/k}" fill="{dark}"/></pattern><rect x="-1200" y="-1200" width="3400" height="3400" fill="url(#p{i})" mask="url(#h{i})"/>'
        o+='</g>'
        if w: o+=ink(il or d,w/k)
        s.top.append(o+'</g>')
    def open(s,t): s.under.append(f'<g transform="{t}">'); s.top.append(f'<g transform="{t}">')
    def close(s): s.under.append('</g>'); s.top.append('</g>')
    def raw(s,x): s.top.append(x)
    def svg(s):
        z,x,y=FITS.get(s.n,(.7,0,0))
        return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1024 1024" width="1024" height="1024"><g transform="translate({512+x} {512+y}) scale({z}) translate(-512 -512)"><g fill="{CREAM}" stroke="{CREAM}" stroke-linejoin="round" stroke-linecap="round">{"".join(s.under)}</g>{"".join(s.top)}</g></svg>'
def ink(d,w=13,c=K):
    """Brush-like line: two strokes, the second nudged, so it swells on one side."""
    a=f'fill="none" stroke="{c}" stroke-linecap="round" stroke-linejoin="round"'
    return f'<path d="{d}" {a} stroke-width="{w}"/><path d="{d}" {a} stroke-width="{w*.8}" transform="translate({w*.2} {w*.32})"/>'
def el(x,y,rx,ry=None): ry=ry or rx; return f'M{x-rx} {y}a{rx} {ry} 0 1 1 {2*rx} 0a{rx} {ry} 0 1 1 {-2*rx} 0Z'
def blob(d,c): return f'<path d="{d}" fill="{c}"/>'
def fly(a,x,y,r,s=1):
    """Fly that did not survive."""
    a.raw(f'<g transform="translate({x} {y}) rotate({r}) scale({s})"><g stroke="{CREAM}" stroke-width="26" stroke-linejoin="round" fill="{CREAM}"><path d="{el(0,0,26,20)}"/><path d="{el(-14,-26,13,22)}"/><path d="{el(16,-26,13,22)}"/></g>{blob(el(-14,-26,13,22),"#CFE6F2")}{ink(el(-14,-26,13,22),6)}{blob(el(16,-26,13,22),"#CFE6F2")}{ink(el(16,-26,13,22),6)}{blob(el(0,0,26,20),K)}<path d="M4 -7 l10 10 m0 -10 l-10 10" stroke="#fff" stroke-width="4"/><path d="M-14 18 l-6 14 M0 20 v14 M12 18 l6 14" stroke="{K}" stroke-width="5"/></g>')
def dragon():
    a=Art('d',(.83,18,2)); R,RD,Y,YD='#E8402F','#8E1230','#FFC65C','#D9772B'
    # blast
    f="M404 560 C352 552 330 500 286 440 C284 478 272 496 250 498 C222 480 196 452 150 440 C172 474 170 500 150 512 C126 514 98 508 66 520 C104 538 116 556 104 580 C92 602 66 616 52 650 C92 638 116 646 120 670 C122 700 108 726 112 764 C138 730 164 724 184 744 C202 768 214 790 246 810 C244 776 254 752 284 742 C330 734 376 700 408 664Z"
    a.part(f,GAS,GASD,sh=(10,-46))
    a.raw(blob("M398 586 C350 576 326 552 288 520 C290 548 272 558 246 552 C222 546 204 540 180 548 C200 566 196 582 176 594 C160 602 152 612 144 628 C172 622 188 634 190 660 C194 682 196 690 204 706 C218 684 240 680 262 690 C300 686 356 664 400 638Z",GASL))
    a.raw(ink("M226 618 C224 588 268 584 270 616 C270 644 236 646 238 620",9))
    # tail thrown up out of the way
    a.part("M470 560 C372 548 306 470 326 372 C336 322 300 296 268 320 L240 268 C300 214 396 240 398 330 C400 396 420 450 506 470Z",R,RD)
    a.part("M300 262 C318 300 306 344 276 372 C262 352 246 346 222 352 C190 340 176 306 184 262 C190 236 200 222 206 200 C250 206 286 226 300 262Z",Y,YD,sh=(14,-24))
    # far legs
    a.part("M640 700 C660 760 660 800 646 822 C660 852 760 850 782 838 C780 810 758 800 744 792 L742 680Z",'#B92A2A',None)
    # body, rump up
    a.part("M392 596 C400 500 500 462 600 500 C710 530 776 610 764 696 C752 790 640 816 548 806 C440 800 384 720 392 596Z",R,RD)
    a.raw(f'<g transform="translate(7 -6)">{blob("M694 790 C730 770 758 736 764 684 C752 650 728 630 700 632 C690 700 690 750 694 790Z",Y)}</g>'+ink("M700 632 C690 690 690 740 692 786",11)+ink("M698 690 Q730 698 760 686 M696 740 Q718 746 742 738",8))
    # spikes on the back
    for x,y,r in((440,500,-28),(500,474,-10)): a.part("M-34 16 L-2 -52 L34 12Z",Y,YD,t=f'translate({x} {y}) rotate({r})',sh=(8,-14),w=11)
    # thigh and foot
    a.part("M408 720 C404 628 520 596 574 668 C606 720 586 776 556 800 C598 800 618 826 604 854 C560 866 470 864 436 854 C412 830 410 780 408 720Z",R,RD)
    a.raw(ink("M560 852 v-22 M524 856 v-22",10)+ink("M452 700 q14 -30 46 -34",9))
    # front arm, braced
    a.part("M604 690 C592 740 606 780 590 812 C582 850 620 862 700 856 C716 826 696 804 676 796 C684 750 686 708 678 690Z",R,None,sil=False,off=(0,0),il="M600 672 C592 730 606 780 590 812 C582 850 620 862 700 856 C716 826 696 804 676 796 C684 750 686 710 680 676")
    a.raw(ink("M628 856 v-20 M660 856 v-20",10))
    # tiny useless wing
    a.part("M560 560 C528 520 470 512 436 532 C458 544 460 560 456 578 C480 570 498 578 504 598 C522 588 544 590 560 606Z",Y,YD,sh=(6,-20),w=11)
    # horns
    a.part("M506 306 C470 270 462 206 492 152 C516 188 560 214 588 238Z",CREAM,'#D8A868',sh=(18,-10))
    a.part("M566 240 C566 206 574 176 592 148 L604 170 L622 152 L632 178 L650 172 C650 196 650 220 656 240Z",CREAM,'#D8A868',sh=(14,-8))
    # head
    a.part("M462 400 C446 276 540 204 640 212 C738 214 790 270 796 334 C862 344 900 396 888 462 C874 556 776 594 668 588 C552 584 474 520 462 400Z",R,RD,sh=(40,-52))
    # flushed cheek
    a.raw(blob(el(560,474,56,38),'#FF8A5C')+ink("M530 462 l14 24 M556 458 l14 24 M582 456 l12 22",8,'#8E1230'))
    # eyes: one bulging, one squeezed
    a.part(el(720,264,82,88),'#FFFDF4','#C9C2D8',sh=(16,-22))
    a.raw(blob(el(690,282,17),K)+ink("M786 226 q-16 4 -22 18 M796 262 q-18 -4 -26 6 M760 200 q-6 12 -16 16",6,'#E8402F'))
    a.raw(ink("M512 300 L590 334 L510 366",17)+ink("M596 292 q14 14 16 34 M598 380 q14 -8 18 -22",9)+ink("M494 262 Q550 238 606 280",20)+ink("M650 150 Q716 104 798 146",20))
    a.under.append(f'<path d="M650 150 Q716 104 798 146" fill="none" stroke-width="76"/>')
    # nostrils
    a.raw(blob(el(822,390,14,10),K)+blob(el(862,408,11,9),K))
    # gritted teeth
    m="M596 452 C660 470 760 462 846 440 C866 470 856 520 826 536 C760 556 670 556 620 540 C590 520 584 480 596 452Z"
    a.part(m,'#FFFDF4',None,sil=False,off=(3,-3))
    a.raw(ink("M602 500 Q720 520 852 488",8)+ink("M646 460 L650 546 M696 464 L698 552 M746 462 L748 552 M794 454 L798 546",8)+ink("M574 436 q12 4 20 18",11)+ink("M866 424 q-10 4 -16 14",11))
    # sweat
    for x,y,r in((438,300,-40),(420,366,-70)): a.part("M0 -28 C16 -4 20 8 20 16 A20 20 0 0 1 -20 16 C-20 8 -16 -4 0 -28Z",'#9BE3FF',None,t=f'translate({x} {y}) rotate({r})',w=9)
    fly(a,300,846,200,1.9)
    return a
def king():
    a=Art('k',(.885,-8,2)); P,PD,V,VD,W,WD='#6B35C9','#2C1070','#8A5A34','#4A2A1C','#FFFDF4','#B9B4CC'; M,MD='#CFF5C6','#5FA867'
    # throne
    a.part("M296 830 L300 330 C286 300 296 262 330 252 C350 186 430 150 512 150 C600 150 676 186 696 252 C730 262 740 300 724 330 L736 830Z",V,VD)
    a.part("M352 800 L354 340 C358 250 430 208 512 208 C596 208 668 250 670 340 L676 800Z",'#C2304E','#6E0F3A',sil=False)
    for x,y in((420,300),(604,300),(400,420),(630,420)): a.raw(blob(el(x,y,11),K))
    # the evidence, creeping out from under the robe
    g="M420 742 C380 760 340 730 330 700 C290 716 250 690 256 650 C212 650 180 612 200 574 C166 548 170 498 208 488 C200 446 240 416 274 434 C300 404 350 420 352 460 C384 474 386 516 360 534 C390 560 376 604 344 606 C372 632 400 640 440 650Z"
    a.part(g,GAS,GASD,sh=(12,-44))
    a.raw(blob("M400 700 C360 690 330 660 306 640 C270 620 244 590 252 556 C226 530 240 490 274 494 C300 480 326 500 318 528 C330 556 312 580 322 600 C350 640 390 650 420 670Z",GASL)+ink("M276 548 C262 520 304 500 312 530 C318 556 286 564 284 542",10)+ink("M330 632 q18 24 44 34 M300 664 q20 20 44 28",9))
    # seat
    a.part("M266 768 C264 746 282 738 306 740 L742 740 C768 738 784 752 780 776 L772 838 C770 856 756 862 736 862 L306 862 C284 862 274 854 272 836Z",V,VD,sh=(14,-30))
    # body, leaning hard to one side
    a.part("M452 540 C400 600 372 690 392 752 C420 800 470 772 520 776 C600 800 700 800 760 764 C784 690 760 600 700 540Z",P,PD,sh=(38,-34))
    a.part("M382 742 C392 716 420 722 440 736 C462 722 490 730 504 748 C530 736 560 744 574 762 C600 748 632 754 646 768 C672 750 706 750 720 764 C742 742 776 748 780 774 C780 800 752 812 728 800 C706 818 672 818 652 804 C626 820 592 816 574 800 C546 812 516 804 502 788 C478 798 452 790 438 776 C410 790 380 772 382 742Z",W,WD,sh=(4,-18),w=11,sil=False)
    for x,y in((420,752),(480,764),(546,780),(612,786),(690,784),(746,776)): a.raw(blob(f"M{x} {y-13} c9 9 9 20 0 24 c-9 -4 -9 -15 0 -24Z",K))
    # head
    a.part("M416 430 C404 312 482 238 588 242 C694 246 764 322 752 436 C776 540 700 612 584 606 C470 600 396 530 416 430Z",M,MD,sh=(36,-46))
    # ears
    a.part("M756 380 C796 366 816 400 800 436 C790 462 764 466 750 452Z",M,MD,sh=(8,-14),w=11)
    # bags, eyes looking away
    for x,y,rx in((512,372,54),(652,372,58)):
        a.part(el(x,y,rx,50),W,None,sil=False,off=(3,-3)); a.raw(blob(el(x+26,y+14,15),K)+f'<path d="M{x-rx-6} {y+2} C{x-rx} {y-62} {x+rx} {y-62} {x+rx+6} {y+2}Z" fill="{M}"/>'+ink(f"M{x-rx-8} {y+4} Q{x} {y-8} {x+rx+8} {y+2}",16)+ink(f"M{x-rx+12} {y+62} Q{x} {y+80} {x+rx-10} {y+60}",9))
    a.raw(ink("M452 316 Q500 296 552 318",20)+ink("M612 298 Q664 254 716 294",20))
    a.raw(blob(el(462,470,38,24),'#FF9C8A')+blob(el(716,466,34,24),'#FF9C8A'))
    # nose and moustache
    a.part("M584 494 C556 470 500 474 468 500 C440 522 410 520 396 500 C392 548 430 580 478 572 C524 572 560 556 586 534 C614 558 652 574 696 570 C748 574 780 538 774 492 C760 514 730 518 704 498 C670 472 612 470 584 494Z",W,WD,sh=(4,-24),sil=False)
    a.part("M540 446 C532 402 556 384 586 384 C620 384 640 406 632 446 C634 484 612 498 586 498 C558 498 538 482 540 446Z",'#F0A08A','#B0483C',sh=(14,-18),sil=False)
    a.raw(ink("M570 588 Q592 598 614 586",12))
    # ermine collar
    a.part("M438 584 C462 566 486 588 496 600 C520 586 552 594 566 612 C590 596 622 598 636 614 C656 594 692 588 706 602 C716 578 750 566 764 590 C776 622 742 648 716 642 C700 664 664 668 644 654 C620 674 582 672 564 656 C540 668 506 660 494 644 C462 650 426 622 438 584Z",W,WD,sh=(4,-18),w=11,sil=False)
    for x,y in((474,612),(530,628),(604,636),(676,630),(730,612)): a.raw(blob(f"M{x} {y-12} c9 9 9 20 0 24 c-9 -4 -9 -15 0 -24Z",K))
    # tea, pinky out
    a.part("M756 640 C800 650 836 660 846 634 L812 590 C790 604 772 606 748 600Z",P,PD,sh=(4,-18))
    a.part("M746 486 L858 486 C862 540 840 566 804 568 C766 566 744 540 746 486Z",W,WD,sh=(12,-14),w=11)
    a.raw(blob(el(802,488,54,11),'#B5672E')+ink(el(802,488,56,12),8))
    a.part("M796 556 C800 532 830 526 850 536 C870 520 880 500 886 484 C902 480 910 494 904 508 C898 534 886 552 874 562 C878 592 856 614 828 612 C804 606 792 584 796 556Z",M,MD,sh=(6,-14),w=11)
    a.raw(ink("M826 556 h30 M824 580 h32",8))
    # crown sliding off
    a.part("M-104 10 L-128 -66 L-66 -34 L-6 -96 L50 -38 L118 -76 L104 14 Q0 40 -104 10Z",'#F5B62E','#A8621A',t='translate(606 246) rotate(13)',sh=(14,-18))
    a.raw('<g transform="translate(606 246) rotate(13)">'+blob(el(0,-20,15,17),'#E8402F')+ink(el(0,-20,15,17),7)+blob(el(-60,-12,10),'#6B35C9')+ink(el(-60,-12,10),6)+blob(el(60,-14,10),'#6B35C9')+ink(el(60,-14,10),6)+'</g>')
    fly(a,196,790,160,1.9)
    return a

def scal(pts,r=.6):
    """Puffy closed outline through pts, clockwise."""
    if sum(p[0]*q[1]-q[0]*p[1] for p,q in zip(pts,pts[1:]+pts[:1]))<0: pts=pts[::-1]
    d=f'M{pts[0][0]} {pts[0][1]}'
    for p,q in zip(pts,pts[1:]+pts[:1]): e=math.dist(p,q)*r; d+=f' A{e:.0f} {e:.0f} 0 0 1 {q[0]} {q[1]}'
    return d+'Z'
def swirl(x,y,s=1,c=K): return f'<g transform="translate({x} {y}) scale({s})">'+ink("M-22 4 C-24 -26 20 -30 24 2 C24 30 -10 32 -8 8 C-6 -4 8 -4 8 6",10,c)+'</g>'
def sweat(a,x,y,r,s=1): a.part("M0 -28 C16 -4 20 8 20 16 A20 20 0 0 1 -20 16 C-20 8 -16 -4 0 -28Z",'#9BE3FF',None,t=f'translate({x} {y}) rotate({r}) scale({s})',w=9,k=s)
def eye(a,x,y,rx,ry,dx,dy,p=15): a.part(el(x,y,rx,ry),'#FFFDF4','#C9C2D8',sh=(12,-16),sil=False,off=(3,-3)); a.raw(blob(el(x+dx,y+dy,p),K))
SKIN,SKIND='#FFC49A','#C8653F'
def ninja():
    a=Art('nin'); N,ND,H,B,BD='#3A4A8C','#141A40','#55A','#E8402F','#8E1230'
    g="M470 640 C392 738 262 726 246 640 C240 604 208 606 196 640 C170 694 92 676 82 596 C74 506 152 436 236 460 C308 482 314 572 250 582 C216 584 206 552 224 534 C190 522 146 552 154 592 C166 606 176 540 246 532 C314 530 316 590 336 620 C356 648 400 630 430 590Z"
    a.part(g,GAS,GASD,sh=(6,-34)); a.raw(ink("M356 674 q30 -4 54 -26 M306 668 q12 10 26 12",9))
    # tiptoe legs
    a.part("M440 690 C408 740 424 784 396 818 C366 826 356 850 372 862 L452 862 C470 846 470 826 484 810 C500 786 520 770 530 740Z",N,ND)
    a.part("M600 690 C664 672 760 684 776 726 C786 766 762 796 764 822 C792 826 806 846 794 862 L706 862 C698 826 712 794 702 770 C676 764 640 782 604 780Z",N,ND)
    a.part("M440 560 C408 640 420 750 500 772 C600 792 690 748 694 664 C694 610 670 560 640 540Z",N,ND)
    a.part("M428 676 C500 706 620 704 694 664 L690 712 C620 750 500 750 430 722Z",B,BD,sil=False,sh=(10,-16),w=11)
    # headband tails
    a.part("M428 318 C378 296 344 306 296 262 C300 306 316 330 342 340 C306 350 276 372 262 412 C330 404 384 380 430 352Z",B,BD,sh=(8,-14))
    a.part("M400 390 C388 250 480 176 592 178 C714 180 796 266 784 392 C780 516 700 588 590 586 C470 584 406 510 400 390Z",N,ND,sh=(34,-46))
    a.part("M412 366 C500 330 690 330 776 366 C788 400 780 450 764 470 C690 496 500 496 424 470 C406 440 402 400 412 366Z",SKIN,SKIND,sil=False,sh=(10,-40))
    a.part("M404 308 C500 268 690 268 776 308 L784 366 C690 328 500 328 400 366Z",B,BD,sil=False,sh=(8,-20),w=11)
    eye(a,520,408,58,56,-30,2,16); eye(a,664,408,62,60,-32,2,16)
    a.raw(ink("M452 354 Q500 344 552 372",20)+ink("M622 372 Q676 340 736 352",20)+ink("M494 484 q26 8 48 -2",8))
    sweat(a,836,300,24,1.25)
    # shhh
    a.part("M690 700 C740 690 756 640 730 600 C712 580 690 590 676 600 L650 660Z",N,ND,sil=True)
    a.part("M556 590 C548 552 570 536 592 534 L590 470 C590 444 628 444 630 470 L632 532 C668 530 690 556 686 594 C684 636 650 650 616 648 C580 646 560 626 556 590Z",SKIN,SKIND,sil=False,sh=(14,-20))
    a.raw(ink("M636 566 h36 M638 592 h36 M634 618 h30",8))
    fly(a,190,790,170,1.9)
    return a
def astronaut():
    a=Art('ast'); W,WD,R,RD='#FFFDF4','#B3AFC8','#E8402F','#8E1230'
    a.open('rotate(14 512 512)')
    g=scal([(470,740),(420,800),(330,820),(270,890),(310,970),(400,980),(470,1030),(560,990),(650,1010),(740,940),(720,850),(630,806),(580,740)],.56)
    a.part(g,GAS,GASD,sh=(14,-60)); a.raw(blob("M490 740 C486 800 440 830 430 870 C460 890 480 880 510 906 C540 880 570 890 600 872 C590 830 560 800 558 740Z",GASL)+swirl(516,880,1.1)+ink("M486 786 v36 M524 790 v44 M560 786 v36",9))
    # legs, arms
    a.part("M416 690 C356 706 322 754 336 800 C300 806 296 846 322 858 C360 868 400 856 412 832 C430 796 470 780 494 764Z",W,WD)
    a.part("M610 690 C674 700 716 740 706 790 C742 792 754 830 730 846 C694 860 650 850 636 826 C616 794 580 782 548 764Z",W,WD)
    a.part("M424 540 C350 556 280 520 262 450 C226 440 222 390 254 380 C276 350 316 366 316 398 C344 420 330 440 334 446 C350 480 400 480 440 480Z",W,WD)
    a.part("M612 540 C690 552 756 516 776 446 C812 436 818 388 786 376 C764 346 724 362 722 394 C696 414 706 436 702 442 C690 478 650 480 604 480Z",W,WD)
    a.part("M404 520 C360 600 366 712 420 762 C490 800 570 796 624 758 C676 700 674 600 636 520Z",W,WD,sh=(30,-34))
    a.part("M440 622 L604 622 L598 716 L448 716Z",'#7FA3C7','#3C5A82',sil=False,sh=(10,-14),w=11)
    a.raw(blob(el(482,656,16),R)+ink(el(482,656,16),7)+blob(el(530,656,16),'#FFC65C')+ink(el(530,656,16),7)+ink("M566 642 v30 M584 642 v30",8)+ink("M470 694 h108",9))
    a.part("M396 512 C440 560 600 560 646 512 L650 556 C600 600 440 600 394 556Z",R,RD,sil=False,sh=(8,-18),w=11)
    # helmet
    a.part(el(520,350,204,200),'#CFEFF7','#8FC4DA',sh=(20,-34))
    a.part("M390 380 C384 270 440 212 522 212 C606 212 660 276 652 380 C650 460 600 510 522 510 C440 510 394 460 390 380Z",'#F6D98C','#B99A3A',sil=False,sh=(20,-24),w=11)
    a.raw(ink("M470 218 q10 -34 40 -38 M516 212 q0 -24 26 -34",11))
    eye(a,464,322,56,66,8,34,14); eye(a,582,322,56,66,-6,34,14)
    a.raw(ink("M408 246 Q440 222 480 240",18)+ink("M566 240 Q604 220 638 246",18))
    a.raw(ink("M500 398 q24 -22 46 0",11))
    c='<clipPath id="astc"><path d="'+el(520,350,196,192)+'"/></clipPath>'
    gg="M300 430 C330 392 370 396 392 424 C414 398 452 398 470 424 C492 402 530 402 548 426 C574 398 614 400 630 426 C654 398 700 400 740 430 L740 570 L300 570Z"
    a.raw(c+f'<g clip-path="url(#astc)">{blob(gg,GAS)}{blob("M300 490 C340 456 380 470 400 490 C440 460 480 470 500 492 C540 462 580 470 600 490 C640 462 690 470 740 490 V570 H300Z",GASD)}{ink("M300 430 C330 392 370 396 392 424 C414 398 452 398 470 424 C492 402 530 402 548 426 C574 398 614 400 630 426 C654 398 700 400 740 430",12)}</g>'+swirl(452,470,.9)+swirl(596,474,.9))
    a.raw(ink(el(520,350,204,200),14)+ink("M662 246 Q696 290 698 342",16,'#FFFFFF'))
    a.close()
    # the fly packed a helmet; it did not help
    fly(a,196,760,160,1.7); a.raw(f'<circle cx="196" cy="766" r="68" fill="#CFEFF7" fill-opacity=".35" stroke="{K}" stroke-width="10"/>'); a.under.append(f'<path d="{el(196,766,68)}" stroke-width="56"/>')
    return a
def wizard():
    a=Art('wiz'); P,PD,W,WD,Y,YD='#3558C8','#152466','#FFFDF4','#B3AFC8','#FFC65C','#B8701F'
    g=scal([(330,830),(270,850),(206,810),(196,742),(150,690),(170,610),(230,590),(300,640),(420,700),(620,700),(716,640),(790,596),(850,630),(860,704),(816,750),(806,816),(740,850),(680,826),(600,860),(510,880),(420,866)],.56)
    a.part(g,GAS,GASD,sh=(10,-50)); a.raw(swirl(234,690,1.3)+swirl(790,700,1.3)+ink("M400 850 v-50 M622 846 v-50 M330 800 v-34 M700 800 v-34",9))
    # legs in stripy socks
    for x,m in((446,1),(566,-1)):
        a.part(f"M{x-22} 690 L{x-20} 830 H{x+22} L{x+24} 690Z",W,None,sil=False); a.raw(ink(f"M{x-18} 736 h36 M{x-18} 772 h36 M{x-18} 808 h36",13,'#E8402F')+ink(f"M{x-22} 700 L{x-20} 830 M{x+24} 700 L{x+22} 830",12))
        a.part("M34 -28 C40 0 34 22 26 24 L-60 24 C-88 20 -96 -14 -76 -26 C-68 -4 -44 -20 -24 -28Z",'#7A4A2A','#3E2212',t=f'translate({x} 850) scale({m} 1)',sh=(8,-14))
    # robe blown up like an umbrella
    a.part("M430 500 C392 566 306 610 214 640 C196 660 206 690 232 684 C262 664 292 700 322 716 C356 700 384 716 414 742 C446 724 480 722 512 744 C544 722 578 724 608 742 C640 716 668 700 702 716 C732 700 760 662 792 682 C818 688 826 656 806 638 C716 610 634 566 598 500Z",P,PD,sh=(20,-46))
    for x,y in((330,660),(700,652),(610,686),(420,692)): a.raw(blob(f"M{x} {y-16} L{x+5} {y-5} L{x+16} {y} L{x+5} {y+5} L{x} {y+16} L{x-5} {y+5} L{x-16} {y} L{x-5} {y-5}Z",Y))
    # arms pushing it down
    a.part("M436 530 C390 556 384 620 420 664 L470 640 C456 610 466 590 490 570Z",P,PD,sh=(8,-20),sil=False)
    a.part("M592 530 C638 556 644 620 608 664 L558 640 C572 610 562 590 538 570Z",P,PD,sh=(8,-20),sil=False)
    for x in(448,580): a.part(el(x,670,36,32),SKIN,SKIND,sil=False,sh=(8,-14)); a.raw(ink(f"M{x-10} 700 v-18 M{x+10} 700 v-18",8))
    # head
    a.part("M396 380 C390 280 440 226 514 226 C590 226 640 280 632 380 C626 470 580 500 514 500 C446 500 402 470 396 380Z",SKIN,SKIND)
    # beard, blown up sideways
    a.part("M404 408 C440 440 480 410 514 414 C550 410 590 440 630 404 C690 420 740 390 786 336 C790 380 780 404 764 420 C796 420 816 410 838 392 C830 450 790 482 750 488 C770 500 786 502 806 498 C770 548 690 556 630 540 C560 570 460 560 424 510 C404 480 396 440 404 408Z",W,WD,sh=(6,-34))
    a.part(el(514,462,30,36),'#5A1428',None,sil=False,off=(0,0)); a.raw(blob(el(514,482,18,12),'#FF7D8A'))
    eye(a,460,330,48,54,6,18,13); eye(a,572,330,48,54,-4,18,13)
    a.part(el(516,392,32,24),'#F0957A','#B0483C',sil=False,sh=(8,-12),w=11)
    a.raw(ink("M402 268 Q432 238 476 256",22,'#B3AFC8')+ink("M556 262 Q590 250 616 274",20,'#B3AFC8'))
    a.raw(blob(el(424,410,26,16),'#FF8A7A')+blob(el(610,410,24,16),'#FF8A7A'))
    # hat, airborne
    a.open('translate(478 226) rotate(-14) scale(1.12)')
    a.part("M-96 6 C-60 -60 -50 -110 -10 -164 C24 -190 76 -176 96 -140 C70 -148 50 -140 44 -120 C54 -70 70 -30 104 0Z",P,PD,sh=(18,-20))
    a.part("M-160 14 C-90 -18 90 -24 162 4 C180 26 150 40 120 40 C40 50 -50 54 -130 48 C-164 44 -176 28 -160 14Z",P,PD,sh=(6,-18))
    a.raw(ink("M-86 -8 Q0 -26 96 -14",20,Y)); a.close()
    # staff, let go of
    a.open('translate(300 330) rotate(-24)')
    a.part("M-14 -30 L14 -30 L12 210 Q0 222 -12 210Z",'#9A6234','#5A3218',sh=(8,0))
    a.part("M-14 -20 C-60 -30 -70 -96 -24 -118 C24 -138 74 -100 62 -52 C54 -20 6 -20 4 -54 C2 -72 22 -78 28 -64 C38 -90 0 -100 -16 -86 C-36 -66 -22 -40 14 -24Z",'#9A6234','#5A3218',sh=(6,-10)); a.close()
    fly(a,770,900,190,1.8)
    return a
def chef():
    a=Art('che'); W,WD,R,RD='#FFFDF4','#B3AFC8','#E8402F','#8E1230'
    g=scal([(410,720),(340,690),(290,610),(200,600),(150,540),(60,570),(40,660),(-10,730),(30,820),(110,840),(160,900),(260,890),(330,900),(410,840)],.56)
    a.part(g,GAS,GASD,sh=(10,-44)); a.raw(blob("M410 750 C330 750 290 690 220 686 C150 670 110 700 130 744 C100 790 150 820 210 806 C270 830 340 820 410 806Z",GASL)+swirl(180,744,1.8)+ink("M290 752 h50 M280 790 h60",10))
    # knees squeezed together
    a.part("M420 760 C410 800 470 820 470 850 L400 852 C384 862 384 884 400 890 L530 890 C536 850 524 800 516 770Z",'#5B6B8C','#2A3350',sh=(8,-20))
    a.part("M646 760 C656 800 590 820 590 850 L664 852 C680 862 680 884 664 890 L534 890 C528 850 540 800 550 770Z",'#5B6B8C','#2A3350',sh=(8,-20))
    # arm behind the back
    a.part("M400 584 C316 590 262 650 290 716 C310 752 356 756 392 744 L410 680Z",W,WD,sh=(6,-24))
    a.part("M392 560 C326 640 332 760 404 794 C490 824 600 824 676 790 C742 754 742 640 676 560Z",W,WD,sh=(34,-36))
    for y in(632,690,746): a.raw(blob(el(500,y,12),K)+blob(el(586,y,12),K))
    # chili arm
    a.part("M660 580 C730 584 776 540 786 470 L852 484 C852 586 784 672 696 684Z",W,WD,sh=(6,-26))
    a.part("M790 420 C740 350 736 226 806 190 C856 164 920 196 918 262 C914 340 862 372 852 430Z",R,RD,sh=(18,-10)); a.raw(ink("M790 250 Q780 290 788 330",15,'#FFFFFF'))
    a.part("M796 218 C806 182 836 172 848 160 C846 134 830 122 836 104 L868 100 C872 126 884 140 880 162 C900 172 922 196 922 226 C900 206 884 214 870 224 C850 202 826 204 796 218Z",'#2F8F3A','#14502A',sh=(8,-10),w=11)
    a.part("M770 450 C764 414 790 396 824 398 C862 398 880 422 872 456 C866 492 842 502 814 498 C786 496 772 478 770 450Z",SKIN,SKIND,sh=(10,-16)); a.raw(ink("M800 424 h56 M798 448 h60 M802 472 h46",8))
    # head about to burst
    a.part("M440 300 C450 250 612 250 622 300 C636 344 716 372 720 452 C722 540 650 566 530 566 C412 566 340 540 344 452 C348 372 426 344 440 300Z",'#FF7455','#C22A2A',sh=(30,-40))
    a.part("M420 548 C480 584 590 584 646 546 L672 588 C600 640 470 640 396 592Z",R,RD,sil=False,sh=(6,-22))
    a.part("M432 326 C404 300 352 280 366 220 C374 180 412 170 434 178 C436 112 520 84 566 122 C612 86 690 116 684 180 C730 196 728 270 684 292 C660 304 640 312 632 326 C570 300 494 300 432 326Z",W,WD,sh=(20,-30))
    a.raw(ink("M470 292 C472 260 466 236 452 216 M536 284 V214 M600 292 C598 262 606 240 620 222",9))
    eye(a,476,390,50,56,14,-8,12); eye(a,588,390,50,56,-14,-8,12)
    a.raw(ink("M424 330 Q466 318 512 346",20)+ink("M552 346 Q598 318 640 330",20)+blob(el(404,482,44,34),'#E8402F')+blob(el(660,482,44,34),'#E8402F')+ink("M380 470 q14 -22 40 -20 M684 470 q-14 -22 -40 -20",9))
    a.part(el(532,452,28,22),'#FF9C7A',None,sil=False,off=(3,-3),w=11)
    a.raw(ink("M524 486 C500 470 460 486 452 512 M540 486 C564 470 604 486 612 512",16)+ink(el(532,524,13,10),9)+ink("M508 516 l-14 -6 M556 516 l14 -6 M510 536 l-12 8 M554 536 l12 8",7))
    sweat(a,330,350,-30,1.3); sweat(a,736,372,34,1.1)
    fly(a,250,520,170,1.8)
    return a
def bot():
    a=Art('bot'); M,MD,D,R,Y='#9DB4C9','#4A6480','#1C2A22','#E8402F','#FFC65C'
    # identical square puffs, right on schedule
    for x,y in((160,650),(100,456),(176,262)):
        a.part("M-72 -4 H-54 V-34 H-10 V-14 H4 V-48 H50 V-22 H72 V30 H52 V48 H-52 V30 H-72Z",GAS,GASD,t=f'translate({x} {y}) scale(1.65)',k=1.65,sh=(16,-26)); a.raw(ink(f"M{x-16} {y+26} h-20 v-50 h60 v44 h-24",12))
    a.part("M420 616 H300 V600 H270 V700 H300 V684 H420Z",'#6E8299','#33475C',sh=(0,-26))
    # tracks
    a.part("M396 770 H672 C722 770 740 800 740 826 C740 856 720 880 672 880 H396 C348 880 328 856 328 826 C328 800 346 770 396 770Z",'#4B4658','#1F1B2A',sh=(10,-24))
    for x in(396,488,580,672): a.raw(blob(el(x,826,27),M)+ink(el(x,826,27),10)+blob(el(x,826,8),K))
    # arm, thumbs-up claw
    a.part("M680 580 C750 590 790 570 800 520 L850 530 C846 620 780 660 680 650Z",'#6E8299','#33475C',sh=(4,-24)); a.raw(ink("M724 594 l-4 48 M766 580 l12 44 M794 548 l46 18",9))
    a.part("M774 520 C768 470 776 440 800 440 L798 372 C798 346 844 346 844 372 L846 436 H890 C904 440 904 524 888 530 H786Z",Y,'#B8701F',sh=(12,-20)); a.raw(ink("M858 466 h36 M858 498 h34",9))
    # body
    a.part("M398 520 H674 C690 520 694 530 694 542 L706 750 C706 772 698 782 680 782 H392 C374 782 366 772 366 750 L378 542 C378 530 384 520 398 520Z",M,MD,sh=(34,-30))
    a.raw(blob(el(536,650,66),'#FFFDF4')+ink(el(536,650,66),13)+f'<path d="M536 650 L578 604 A62 62 0 0 1 598 650Z" fill="{R}"/>'+ink("M536 650 L584 622",13)+blob(el(536,650,10),K)+ink("M492 640 h10 M508 606 l8 10 M544 594 v10",8))
    for x,y in((404,552),(668,552),(396,752),(678,752)): a.raw(blob(el(x,y,10),K))
    # antenna, head
    a.part("M526 206 V146 H546 V206Z",'#6E8299',None); a.part(el(536,122,34),R,'#8E1230',sh=(10,-12))
    a.raw(ink("M474 116 q-12 -28 4 -54 M598 116 q12 -28 -4 -54",10,CREAM))
    a.part("M302 330 H350 V424 H302 C284 420 284 336 302 330Z M722 330 H770 C788 336 788 420 770 424 H722Z",'#6E8299','#33475C',sh=(4,-20))
    a.part("M372 196 H700 C730 196 742 210 742 236 V490 C742 520 728 534 700 534 H372 C344 534 330 520 330 490 V236 C330 210 344 196 372 196Z",M,MD,sh=(34,-34))
    a.part("M392 236 H680 C698 236 704 244 704 260 V462 C704 482 696 490 680 490 H392 C376 490 368 482 368 462 V260 C368 244 376 236 392 236Z",D,None,sil=False,off=(0,0))
    e='#CFF5C6'
    a.raw(f'<g fill="{e}"><path d="M430 280 h54 v72 h-54z M588 280 h54 v72 h-54z M448 392 h26 v26 h124 v-26 h26 v52 h-26 v18 h-124 v-18 h-26z"/></g><g fill="{D}"><path d="M462 288 h14 v22 h-14z M620 288 h14 v22 h-14z"/></g><g fill="#FF8A7A"><path d="M394 380 h30 v16 h-30z M648 380 h30 v16 h-30z"/></g>')
    fly(a,226,812,190,1.9)
    return a
def phantom():
    a=Art('pha'); W,WD='#F7F2FF','#A99AD6'
    g=scal([(360,860),(290,880),(230,840),(160,830),(130,760),(170,700),(130,630),(180,570),(250,580),(330,640),(700,640),(780,600),(850,640),(860,710),(900,770),(860,840),(790,850),(730,890),(640,860),(500,880)],.56)
    a.part(g,GAS,GASD,sh=(12,-50)); a.raw(swirl(212,650,1.3)+swirl(822,720,1.3)+swirl(236,780,1))
    # someone's feet
    for x,m in((456,1),(606,-1)):
        a.part(f"M{x-20} 740 V870 H{x+20} V740Z",SKIN,SKIND,sil=False,sh=(12,0)); a.raw(ink(f"M{x-16} 842 h32",16,'#FFFDF4'))
        a.part("M32 -26 C40 0 38 26 28 30 L-70 30 C-96 26 -92 -6 -66 -10 C-46 -14 -34 -22 -26 -30Z",'#E8402F','#8E1230',t=f'translate({x} 888) scale({m} 1)',sh=(6,-14)); a.raw(ink(f"M{x-m*88} 914 H{x+m*30}",12,'#FFFDF4'))
    a.part("M290 720 C318 600 292 190 532 184 C770 190 744 600 790 706 C806 764 758 790 724 750 C700 726 676 742 660 780 C640 822 590 820 568 780 C552 750 520 750 504 782 C484 826 432 822 412 784 C396 750 372 738 352 764 C322 800 280 780 290 720Z",W,WD,sh=(40,-40))
    # sheet folds
    a.raw(ink("M420 700 Q428 650 418 610 M660 706 Q650 660 662 620",10,'#A99AD6'))
    # one eye huge, one giving up
    a.part(el(446,360,64,74),'#FFFDF4','#C9C2D8',sh=(14,-18),sil=False,off=(3,-3)); a.raw(blob(el(472,372,15),K)+ink("M392 330 q14 4 20 14 M388 366 q14 -2 22 4",6,'#E8402F'))
    a.raw(ink("M676 316 L592 356 L680 392",18)+ink("M376 270 Q420 232 486 262",20)+ink("M584 292 Q636 246 694 280",20))
    a.raw(blob(el(400,468,40,26),'#8FE07A')+blob(el(676,456,38,26),'#8FE07A'))
    # mouth with the tongue out
    a.part("M456 580 C500 552 580 552 628 578 C634 618 590 640 542 638 C494 640 452 618 456 580Z",'#5A1428',None,sil=False,off=(0,0))
    a.part("M524 604 C540 590 588 592 602 606 C616 648 612 690 580 694 C544 696 524 652 524 604Z",'#FF7D8A','#C23A55',sil=False,sh=(8,-14),w=11); a.raw(ink("M564 616 q8 24 8 42",8,'#C23A55'))
    # clothespin
    a.open('translate(536 442) rotate(7)')
    a.part("M-34 -110 L-8 -116 L-2 -20 L4 -116 L32 -110 L26 58 C24 74 6 72 4 58 L0 34 L-4 58 C-6 72 -26 74 -28 58Z",'#F0B060','#A8621A',sil=False,sh=(10,0))
    a.raw(ink("M-32 -18 H30 M-30 0 H28",10,'#8C98A8')+ink("M0 -20 V30",8)); a.close()
    sweat(a,352,420,10,1.1)
    fly(a,250,936,200,1.8)
    return a
ORDER=[('avatar_gas_monarch',king),('avatar_backdraft_dragon',dragon),('avatar_silent_ninja',ninja),('avatar_methane_astronaut',astronaut),('avatar_wind_wizard',wizard),('avatar_chef_chili',chef),('avatar_toot_bot',bot),('avatar_phantom_whiff',phantom)]
ALL=ORDER
RING=['#5BE4FF','#7CFF3A','#E9FF4A','#FFA530','#FF3B6B']
def main(ALL):
    import json
    h='<body style="margin:0;background:#0B0E0B;width:1540px"><div style="display:flex;flex-wrap:wrap;gap:16px;padding:16px">'; p=''; S={}
    for n,f in ALL:
        S[n]=f().svg(); open(n+'.svg','w').write(S[n]); h+=f'<img src="{n}.svg" width=365 height=365 style="background:#1A211A">'
        for c in RING: p+=f'<div style="flex:none;width:46px;height:46px;box-sizing:border-box;border:3px solid {c};border-radius:50%;background:#121512;display:grid;place-items:center;overflow:hidden"><img src="{n}.svg" width=40 height=40></div>'
    open('review.html','w').write(h+f'</div><div style="display:grid;grid-template-columns:repeat(20,46px);gap:14px 28px;padding:10px 20px">{p}</div>')
    open('fit.html','w').write('<body><pre id=o></pre><script>const S='+json.dumps(S).replace('</','<\\/')+''';(async()=>{for(const n in S){const i=new Image();i.src='data:image/svg+xml,'+encodeURIComponent(S[n]);await i.decode();const c=document.createElement('canvas');c.width=c.height=1024;const x=c.getContext('2d');x.drawImage(i,0,0);const d=x.getImageData(0,0,1024,1024).data;let P=[],e=0;for(let q=0;q<1024;q++)for(let p=0;p<1024;p++)if(d[(q*1024+p)*4+3]>40){if(p<2||q<2||p>1021||q>1021)e++;if(p%3==0&&q%3==0)P.push([p,q])}
const far=(a,b)=>{let m=0,w;for(const v of P){const r=Math.hypot(v[0]-a,v[1]-b);if(r>m){m=r;w=v}}return[m,w]};let a=512,b=512;const m0=far(a,b)[0];for(let k=1;k<400;k++){const w=far(a,b)[1];a+=(w[0]-a)/(k+1);b+=(w[1]-b)/(k+1)}
o.textContent+='FIT '+[n,m0.toFixed(1),far(a,b)[0].toFixed(1),a.toFixed(1),b.toFixed(1),e,d[3]].join(' ')+'\\n'}})()</script>''')
if __name__=='__main__': main(ALL)
